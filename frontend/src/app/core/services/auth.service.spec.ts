import { internalPath } from './auth.service';

describe('internalPath', () => {
  it('keeps paths inside the application', () => {
    expect(internalPath('/invitation/abc?x=1')).toBe('/invitation/abc?x=1');
  });

  for (const path of [null, '', 'https://evil.example', '//evil.example', '/\\evil.example', 'javascript:alert(1)']) {
    it(`rejects ${JSON.stringify(path)} as a redirect target`, () => {
      expect(internalPath(path)).toBe('/tableau-de-bord');
    });
  }
});
