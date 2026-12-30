"""Follow the ball and measure which team controls it."""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np

MAX_GAP_S = 1.0
# Limits are expressed in player sizes because they must work without a calibrated pitch.
MAX_SPEED_SIZES = 35.0
CONTROL_SIZES = 1.4
MIN_VISIBLE_SHARE = 0.4
MIN_CONTROLLED_S = 8.0


@dataclass
class BallSighting:
    """A possible ball in one sampled frame, in the segment's stabilised coordinates."""

    time: float
    segment: int
    point: np.ndarray
    score: float
    player_size: float


def _without_fixtures(items: list[BallSighting], duration: float) -> list[BallSighting]:
    """Drop things that never move, such as a penalty spot or a spare ball."""
    kept = []
    for item in items:
        same = [
            o.time
            for o in items
            if o.segment == item.segment
            and np.linalg.norm(o.point - item.point) < 0.25 * item.player_size
        ]
        if max(same) - min(same) < 0.6 * duration or len(set(same)) < 5:
            kept.append(item)
    return kept


def follow_ball(items: list[BallSighting], duration: float) -> dict[float, BallSighting]:
    """Pick the most convincing continuous path; returns at most one sighting per frame."""
    items = sorted(_without_fixtures(items, duration), key=lambda o: o.time)
    gain = np.zeros(len(items))
    previous = np.full(len(items), -1)
    start = 0
    for i, item in enumerate(items):
        while items[start].time < item.time - 4.0:
            start += 1
        best = 0.0
        for j in range(start, i):
            other = items[j]
            elapsed = item.time - other.time
            if elapsed <= 0:
                continue
            total = gain[j] - 0.1 * elapsed
            if elapsed <= MAX_GAP_S and other.segment == item.segment:
                reach = MAX_SPEED_SIZES * elapsed * item.player_size
                distance = float(np.linalg.norm(item.point - other.point))
                total -= 0.3 * distance / reach if distance <= reach else 1.5
            else:
                total -= 0.5
            if total > best:
                best, previous[i] = total, j
        gain[i] = best + item.score
    path: dict[float, BallSighting] = {}
    i = int(gain.argmax()) if len(items) else -1
    while i >= 0:
        path[items[i].time] = items[i]
        i = previous[i]
    return path


def possession(
    path: dict[float, BallSighting],
    players: list[tuple[str | None, list]],
    frames: int,
    step_s: float,
) -> dict[str, float] | None:
    """Percentage of controlled time for teams A and B, or None when the ball was seen too little.

    `players` pairs each player's team with their observations. After losing contact, a team keeps
    the ball until an opponent controls it, so passes count for the passing team.
    """
    if frames == 0 or len(path) < MIN_VISIBLE_SHARE * frames:
        return None
    at: dict[float, list] = {}
    for team, observations in players:
        for item in observations:
            at.setdefault(item.time, []).append((team, item))
    time_by_team = {"A": 0.0, "B": 0.0}
    owner: str | None = None
    last_seen = -np.inf
    for time in sorted(path):
        ball = path[time]
        near = [
            (float(np.linalg.norm(item.ground - ball.point)) / item.size, team)
            for team, item in at.get(time, [])
            if item.segment == ball.segment
        ]
        if time - last_seen > 3.0:
            owner = None
        last_seen = time
        if near and min(near)[0] <= CONTROL_SIZES:
            owner = min(near, key=lambda n: n[0])[1]
        if owner:
            time_by_team[owner] += step_s
    controlled = sum(time_by_team.values())
    if controlled < MIN_CONTROLLED_S:
        return None
    return {team: 100 * seconds / controlled for team, seconds in time_by_team.items()}
