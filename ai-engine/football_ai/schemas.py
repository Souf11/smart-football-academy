from __future__ import annotations
from dataclasses import dataclass, field, asdict
from typing import Any

@dataclass
class AnalysisConfig:
    category: str = "U19"
    camera_mode: str = "mobile"          # mobile | fixed
    tracker: str = "botsort.yaml"        # botsort.yaml | bytetrack.yaml
    pitch_length_m: float = 105.0
    pitch_width_m: float = 68.0
    max_seconds: float | None = None
    player_imgsz: int = 1280
    ball_imgsz: int = 1280
    ball_conf: float = 0.15
    target_track_ids: list[int] = field(default_factory=list)
    def validate(self) -> None:
        if self.camera_mode not in {"mobile","fixed"}: raise ValueError("camera_mode must be mobile or fixed")
        if self.pitch_length_m <= 0 or self.pitch_width_m <= 0: raise ValueError("pitch dimensions must be positive")
        if not 0 <= self.ball_conf <= 1: raise ValueError("ball_conf must be in [0,1]")
    def to_dict(self) -> dict[str,Any]: return asdict(self)
