import { areaBounds, boxAt, isConvex, pitchLines, squareToQuad } from './video-geometry';

describe('video geometry', () => {
  const quad = [{ x: 0.2, y: 0.1 }, { x: 0.8, y: 0.15 }, { x: 0.95, y: 0.9 }, { x: 0.05, y: 0.85 }];

  it('accepts ordered corners and rejects crossed or collapsed ones', () => {
    expect(isConvex(quad)).toBeTrue();
    expect(isConvex([quad[0], quad[2], quad[1], quad[3]])).toBeFalse();
    expect(isConvex([quad[0], quad[0], quad[2], quad[3]])).toBeFalse();
  });

  it('maps the corners of the unit square exactly onto the marked corners', () => {
    const map = squareToQuad(quad);
    [[0, 0], [1, 0], [1, 1], [0, 1]].forEach(([u, v], i) => {
      expect(map(u, v).x).toBeCloseTo(quad[i].x, 9);
      expect(map(u, v).y).toBeCloseTo(quad[i].y, 9);
    });
  });

  it('keeps every marking inside the chosen area', () => {
    for (const area of ['FULL', 'LEFT_HALF', 'RIGHT_HALF', 'LEFT_BOX', 'RIGHT_BOX'] as const) {
      const [x0, y0, x1, y1] = areaBounds(area, 105, 68);
      pitchLines(area, 105, 68).flat().forEach(([x, y]) => {
        expect(x).toBeGreaterThanOrEqual(x0 - 0.02);
        expect(x).toBeLessThanOrEqual(x1 + 0.02);
        expect(y).toBeGreaterThanOrEqual(y0);
        expect(y).toBeLessThanOrEqual(y1);
      });
    }
  });

  it('interpolates between samples but does not invent a position in a long gap', () => {
    const points = [[0, 100, 100, 10, 20], [2, 120, 100, 10, 20], [60, 500, 500, 10, 20]];
    expect(boxAt(points, 0.1)?.x).toBeCloseTo(110);
    expect(boxAt(points, 3)).toBeNull();
    expect(boxAt(points, 6)?.x).toBe(500);
    expect(boxAt(points, 9)).toBeNull();
    expect(boxAt([], 1)).toBeNull();
  });
});
