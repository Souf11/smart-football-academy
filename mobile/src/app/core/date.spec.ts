import { dateKey, daysFrom, monday } from './date';

describe('date helpers', () => {
  it('formats the local calendar day', () => {
    expect(dateKey(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05');
  });

  it('crosses month and year boundaries without changing the input', () => {
    const date = new Date(2026, 11, 31);
    expect(dateKey(daysFrom(date, 1))).toBe('2027-01-01');
    expect(dateKey(date)).toBe('2026-12-31');
  });

  it('starts the week on Monday, including for a Sunday', () => {
    expect(monday(new Date(2026, 11, 27, 15))).toEqual(new Date(2026, 11, 21));
    expect(monday(new Date(2026, 11, 28, 15))).toEqual(new Date(2026, 11, 28));
  });
});
