import { ImagePoint, PitchArea } from '../../core/models/video-analysis.model';

const BOX_DEPTH = 16.5;
const BOX_WIDTH = 40.32;

export interface Box { x: number; y: number; width: number; height: number }

/** Corners must turn the same way all around, otherwise the shape crosses itself. */
export function isConvex(points: ImagePoint[]): boolean {
  return points.length === 4 && points.every((a, i) => {
    const b = points[(i + 1) % 4];
    const c = points[(i + 2) % 4];
    return (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) > 1e-4;
  });
}

/** Maps the unit square onto four corners (projective transform). */
export function squareToQuad([p0, p1, p2, p3]: ImagePoint[]): (u: number, v: number) => ImagePoint {
  const dx1 = p1.x - p2.x, dx2 = p3.x - p2.x, sx = p0.x - p1.x + p2.x - p3.x;
  const dy1 = p1.y - p2.y, dy2 = p3.y - p2.y, sy = p0.y - p1.y + p2.y - p3.y;
  const det = dx1 * dy2 - dx2 * dy1;
  const g = (sx * dy2 - dx2 * sy) / det;
  const h = (dx1 * sy - sx * dy1) / det;
  return (u, v) => {
    const w = g * u + h * v + 1;
    return {
      x: ((p1.x - p0.x + g * p1.x) * u + (p3.x - p0.x + h * p3.x) * v + p0.x) / w,
      y: ((p1.y - p0.y + g * p1.y) * u + (p3.y - p0.y + h * p3.y) * v + p0.y) / w,
    };
  };
}

/** Pitch markings of the chosen area as lines in metres, so the coach can check the alignment. */
export function pitchLines(area: PitchArea, length: number, width: number): [number, number][][] {
  const top = (width - BOX_WIDTH) / 2;
  const left: [number, number][] = [[0, top], [BOX_DEPTH, top], [BOX_DEPTH, width - top], [0, width - top]];
  const right = left.map(([x, y]): [number, number] => [length - x, y]);
  const circle = Array.from({ length: 41 }, (_, i): [number, number] =>
    [length / 2 + 9.15 * Math.cos((i * Math.PI) / 20), width / 2 + 9.15 * Math.sin((i * Math.PI) / 20)]);
  const halfway: [number, number][] = [[length / 2, 0], [length / 2, width]];
  switch (area) {
    case 'FULL': return [halfway, circle, left, right];
    case 'LEFT_HALF': return [left, circle.filter(([x]) => x <= length / 2 + 0.01)];
    case 'RIGHT_HALF': return [right, circle.filter(([x], i) => x >= length / 2 - 0.01 && i <= 10), circle.slice(30)];
    default: return [];
  }
}

export function areaBounds(area: PitchArea, length: number, width: number): [number, number, number, number] {
  const top = (width - BOX_WIDTH) / 2;
  switch (area) {
    case 'FULL': return [0, 0, length, width];
    case 'LEFT_HALF': return [0, 0, length / 2, width];
    case 'RIGHT_HALF': return [length / 2, 0, length, width];
    case 'LEFT_BOX': return [0, top, BOX_DEPTH, width - top];
    case 'RIGHT_BOX': return [length - BOX_DEPTH, top, length, width - top];
  }
}

/** Position of a player at a moment, or null when the player was not being followed. */
export function boxAt(points: number[][], seconds: number, maxGapSeconds = 1.2): Box | null {
  const t = seconds * 10;
  let low = 0;
  let high = points.length;
  while (low < high) {
    const middle = (low + high) >> 1;
    if (points[middle][0] <= t) low = middle + 1; else high = middle;
  }
  const before = points[low - 1];
  const after = points[low];
  const toBox = ([, x, y, width, height]: number[]): Box => ({ x, y, width, height });
  if (!before) return after && after[0] - t <= 2 ? toBox(after) : null;
  if (!after) return t - before[0] <= 4 ? toBox(before) : null;
  if (after[0] - before[0] > maxGapSeconds * 10) return t - before[0] <= 4 ? toBox(before) : null;
  const ratio = (t - before[0]) / (after[0] - before[0]);
  return toBox(before.map((value, i) => value + (after[i] - value) * ratio));
}
