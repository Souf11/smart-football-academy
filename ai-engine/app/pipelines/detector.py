"""Player detection with a YOLO model, run on tiles so distant players stay visible."""

from __future__ import annotations

import math
from dataclasses import dataclass

import cv2
import numpy as np

from app.core.config import Settings

TILE = 640
OVERLAP = 0.15
# The model is most reliable when players are about this many pixels across (sqrt of box area).
TARGET_PLAYER_PX = 26.0


@dataclass
class Detections:
    """Pixel boxes (x1, y1, x2, y2) with their scores, for one frame."""

    boxes: np.ndarray
    scores: np.ndarray
    ball_boxes: np.ndarray
    ball_scores: np.ndarray
    is_goalkeeper: np.ndarray | None = None


def _starts(length: int) -> list[int]:
    if length <= TILE:
        return [0]
    count = math.ceil((length - TILE * OVERLAP) / (TILE * (1 - OVERLAP)))
    return [round(i * (length - TILE) / (count - 1)) for i in range(count)]


def merge_overlapping(boxes: np.ndarray, scores: np.ndarray) -> np.ndarray:
    """Indices kept after removing duplicates, including players cut in two by a tile edge."""
    order = np.argsort(-scores)
    area = (boxes[:, 2] - boxes[:, 0]) * (boxes[:, 3] - boxes[:, 1])
    kept: list[int] = []
    while len(order):
        best, rest = order[0], order[1:]
        kept.append(int(best))
        size = np.minimum(boxes[best, 2:], boxes[rest, 2:]) - np.maximum(
            boxes[best, :2], boxes[rest, :2]
        )
        shared = np.clip(size, 0, None).prod(axis=1)
        iou = shared / (area[best] + area[rest] - shared)
        contained = shared / np.minimum(area[best], area[rest])
        order = rest[(iou < 0.5) & (contained < 0.8)]
    return np.array(kept, dtype=int)


class PlayerDetector:
    """Finds the players and the ball in a frame."""

    def __init__(self, settings: Settings) -> None:
        import torch
        from ultralytics import YOLO

        self._model = YOLO(settings.yolo_weights_path)
        self._device = settings.inference_device or (
            "cuda:0"
            if torch.cuda.is_available()
            else "mps"
            if torch.backends.mps.is_available()
            else "cpu"
        )
        self._confidence = settings.detection_confidence
        names = {name.lower(): index for index, name in self._model.names.items()}
        # Prefer multi-class football models (ball, goalkeeper, player, referee) so referees
        # are excluded at detection time. Still accepts 2-class or COCO models.
        self._player = names.get("player", names.get("person"))
        self._goalkeeper = names.get("goalkeeper")
        self._ball = names.get("ball", names.get("sports ball"))
        if self._player is None or self._ball is None:
            raise ValueError("The model must detect players and the ball")
        self._player_classes = [
            c for c in (self._player, self._goalkeeper) if c is not None
        ]
        self._scale: float | None = None

    def detect(self, frame: np.ndarray, region: np.ndarray | None = None) -> Detections:
        """Detect players; `region` is an optional polygon outside which tiles are skipped."""
        if self._scale is None:
            self._scale = self._choose_scale(frame)
        return self._run(frame, self._scale, region)

    def _choose_scale(self, frame: np.ndarray) -> float:
        longest = max(frame.shape[:2])
        # Look at the whole picture first (large players), then in detail (small players).
        for scale in (TILE / longest, min(1.0, 1920 / longest), 1.0):
            boxes = self._run(frame, min(1.0, scale), None).boxes
            if len(boxes) >= 5:
                size = float(np.median(np.sqrt((boxes[:, 2:] - boxes[:, :2]).prod(axis=1))))
                if size * min(1.0, scale) >= 0.7 * TARGET_PLAYER_PX:
                    return min(1.0, max(TILE / longest, TARGET_PLAYER_PX / size))
        return 1.0

    def _run(self, frame: np.ndarray, scale: float, region: np.ndarray | None) -> Detections:
        image = frame
        if scale < 1.0:
            image = cv2.resize(frame, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
        height, width = image.shape[:2]
        tiles = [(x, y) for y in _starts(height) for x in _starts(width)]
        if region is not None:
            mask = np.zeros((height, width), np.uint8)
            cv2.fillPoly(mask, [np.int32(np.clip(region * scale, -1e5, 1e5))], 1)
            tiles = [(x, y) for x, y in tiles if mask[y : y + TILE, x : x + TILE].any()]

        boxes: list[np.ndarray] = []
        scores: list[np.ndarray] = []
        labels: list[np.ndarray] = []
        for start in range(0, len(tiles), 8):
            batch = tiles[start : start + 8]
            results = self._model.predict(
                [image[y : y + TILE, x : x + TILE] for x, y in batch],
                imgsz=TILE,
                conf=self._confidence,
                classes=[*self._player_classes, self._ball],
                device=self._device,
                verbose=False,
            )
            for (x, y), result in zip(batch, results):
                if result.boxes is not None and len(result.boxes):
                    boxes.append(result.boxes.xyxy.cpu().numpy() + [x, y, x, y])
                    scores.append(result.boxes.conf.cpu().numpy())
                    labels.append(result.boxes.cls.cpu().numpy())
        if not boxes:
            return Detections(
                np.zeros((0, 4)),
                np.zeros(0),
                np.zeros((0, 4)),
                np.zeros(0),
                np.zeros(0, dtype=bool),
            )
        all_boxes = np.concatenate(boxes) / scale
        all_scores = np.concatenate(scores)
        all_labels = np.concatenate(labels)
        player_mask = np.isin(all_labels, self._player_classes)
        if player_mask.any():
            p_boxes = all_boxes[player_mask]
            p_scores = all_scores[player_mask]
            p_labels = all_labels[player_mask]
            kept_p = merge_overlapping(p_boxes, p_scores)
            out_boxes = p_boxes[kept_p]
            out_scores = p_scores[kept_p]
            out_gk = (
                (p_labels[kept_p] == self._goalkeeper)
                if self._goalkeeper is not None
                else np.zeros(len(kept_p), dtype=bool)
            )
        else:
            out_boxes = np.zeros((0, 4))
            out_scores = np.zeros(0)
            out_gk = np.zeros(0, dtype=bool)
        ball_mask = all_labels == self._ball
        if ball_mask.any():
            b_boxes = all_boxes[ball_mask]
            b_scores = all_scores[ball_mask]
            kept_b = merge_overlapping(b_boxes, b_scores)
            out_ball_boxes = b_boxes[kept_b]
            out_ball_scores = b_scores[kept_b]
        else:
            out_ball_boxes = np.zeros((0, 4))
            out_ball_scores = np.zeros(0)
        return Detections(out_boxes, out_scores, out_ball_boxes, out_ball_scores, out_gk)
