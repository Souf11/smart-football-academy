"""Group players into two teams by shirt colour."""

from __future__ import annotations

import cv2
import numpy as np

_WEIGHTS = np.array([0.5, 1.0, 1.0])
MAX_HUE_GAP = 13.0


def split_teams(colours: np.ndarray, weights: np.ndarray) -> list[str | None]:
    """Return "A", "B" or None (referee, goalkeeper, unclear) for each Lab colour."""
    if len(colours) < 4:
        return [None] * len(colours)
    points = colours * _WEIGHTS
    best: tuple[float, np.ndarray, np.ndarray] | None = None
    for i in range(len(points)):
        for j in range(i + 1, len(points)):
            centres = points[[i, j]]
            for _ in range(8):
                distance = np.linalg.norm(points[:, None] - centres[None], axis=2)
                label = distance.argmin(axis=1)
                if len(set(label)) < 2:
                    break
                centres = np.array([np.median(points[label == k], axis=0) for k in (0, 1)])
            distance = np.linalg.norm(points[:, None] - centres[None], axis=2)
            # Capping the cost keeps a referee or goalkeeper from claiming a team of their own.
            cost = float((np.minimum(distance.min(axis=1), 25) * weights).sum())
            if best is None or cost < best[0] - 1e-9:
                best = (cost, centres, distance)
    _, centres, distance = best
    gap = float(np.linalg.norm(centres[0] - centres[1]))
    if gap < 18:
        return [None] * len(colours)
    label = distance.argmin(axis=1)
    # Lighting changes how bright a shirt looks far more than its hue, so hue is checked apart.
    hue = np.linalg.norm(points[:, None, 1:] - centres[None, :, 1:], axis=2)
    names = ("A", "B") if weights[label == 0].sum() >= weights[label == 1].sum() else ("B", "A")
    return [
        names[k] if distance[i, k] <= 0.45 * gap and hue[i, k] <= MAX_HUE_GAP else None
        for i, k in enumerate(label)
    ]


def to_hex(colour: np.ndarray) -> str:
    """CSS colour of an OpenCV Lab value."""
    pixel = np.uint8([[np.clip(colour, 0, 255)]])
    blue, green, red = cv2.cvtColor(pixel, cv2.COLOR_LAB2BGR)[0, 0]
    return f"#{red:02x}{green:02x}{blue:02x}"
