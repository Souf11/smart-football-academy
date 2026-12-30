"""Pitch calibration and camera-motion compensation."""

from __future__ import annotations

import cv2
import numpy as np

from app.models.events import PitchCalibration

BOX_DEPTH_M = 16.5
BOX_WIDTH_M = 40.32


def apply_homography(matrix: np.ndarray, points: np.ndarray) -> np.ndarray:
    """Map an (N, 2) array of points through a 3x3 homography."""
    points = np.asarray(points, dtype=np.float64).reshape(-1, 2)
    mapped = np.column_stack([points, np.ones(len(points))]) @ matrix.T
    return mapped[:, :2] / mapped[:, 2:3]


def image_to_pitch(calibration: PitchCalibration, width: int, height: int) -> np.ndarray:
    """Homography from calibration-frame pixels to metres, from the four marked corners.

    Points are ordered top-left, top-right, bottom-right, bottom-left as seen in the image.
    """
    length, breadth = calibration.lengthM, calibration.widthM
    box_top = (breadth - BOX_WIDTH_M) / 2
    x0, y0, x1, y1 = {
        "FULL": (0.0, 0.0, length, breadth),
        "LEFT_HALF": (0.0, 0.0, length / 2, breadth),
        "RIGHT_HALF": (length / 2, 0.0, length, breadth),
        "LEFT_BOX": (0.0, box_top, BOX_DEPTH_M, breadth - box_top),
        "RIGHT_BOX": (length - BOX_DEPTH_M, box_top, length, breadth - box_top),
    }[calibration.area]
    source = np.float32([[p.x * width, p.y * height] for p in calibration.points])
    target = np.float32([[x0, y0], [x1, y0], [x1, y1], [x0, y1]])
    return cv2.getPerspectiveTransform(source, target).astype(np.float64)


class CameraMotion:
    """Maps every frame into the first frame of its shot, absorbing drift and pans.

    `segment` increases when the picture cannot be aligned any more (a cut or a very fast pan).
    """

    _WORK_WIDTH = 960
    _MIN_INLIERS = 25

    def __init__(self) -> None:
        self.segment = 0
        self._key_gray: np.ndarray | None = None
        self._key_points: np.ndarray | None = None
        self._key_to_origin = np.eye(3)

    def update(self, frame: np.ndarray, moving_boxes: np.ndarray) -> np.ndarray:
        """Return the homography from this frame to the origin frame of the current segment."""
        scale = min(1.0, self._WORK_WIDTH / frame.shape[1])
        gray = cv2.cvtColor(
            cv2.resize(frame, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA),
            cv2.COLOR_BGR2GRAY,
        )
        if self._key_gray is None:
            self._set_key(gray, moving_boxes * scale, np.eye(3))
            return np.eye(3)

        to_key, inliers = self._align(gray)
        if to_key is None:
            self.segment += 1
            self._set_key(gray, moving_boxes * scale, np.eye(3))
            return np.eye(3)

        scaling = np.diag([scale, scale, 1.0])
        to_origin = self._key_to_origin @ np.linalg.inv(scaling) @ to_key @ scaling
        if inliers < 0.5 * len(self._key_points):
            # The view has moved far from the key frame: continue from the current one.
            self._set_key(gray, moving_boxes * scale, to_origin)
        return to_origin

    def _align(self, gray: np.ndarray) -> tuple[np.ndarray | None, int]:
        points = self._key_points
        if points is None or len(points) < self._MIN_INLIERS:
            # A featureless picture gives nothing to align on; assume the camera did not move.
            similar = float(cv2.absdiff(gray, self._key_gray).mean()) < 25
            return (np.eye(3), len(points) if points is not None else 0) if similar else (None, 0)
        window = {"winSize": (31, 31), "maxLevel": 4}
        moved, ok, _ = cv2.calcOpticalFlowPyrLK(self._key_gray, gray, points, None, **window)
        back, ok_back, _ = cv2.calcOpticalFlowPyrLK(gray, self._key_gray, moved, None, **window)
        consistent = np.linalg.norm(back - points, axis=2).ravel() < 1.0
        good = (ok.ravel() == 1) & (ok_back.ravel() == 1) & consistent
        if good.sum() < self._MIN_INLIERS:
            return None, 0
        matrix, mask = cv2.findHomography(moved[good], points[good], cv2.RANSAC, 1.5)
        inliers = int(mask.sum()) if mask is not None else 0
        return (
            (matrix, inliers) if matrix is not None and inliers >= self._MIN_INLIERS else (None, 0)
        )

    def _set_key(self, gray: np.ndarray, boxes: np.ndarray, to_origin: np.ndarray) -> None:
        mask = np.full(gray.shape, 255, np.uint8)
        for x1, y1, x2, y2 in boxes.astype(int):
            mask[max(y1 - 3, 0) : y2 + 3, max(x1 - 3, 0) : x2 + 3] = 0
        self._key_gray = gray
        self._key_points = cv2.goodFeaturesToTrack(gray, 500, 0.01, 10, mask=mask)
        self._key_to_origin = to_origin
