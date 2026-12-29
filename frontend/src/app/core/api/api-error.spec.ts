import { HttpErrorResponse } from '@angular/common/http';
import { apiErrorMessage } from './api-error';

describe('apiErrorMessage', () => {
  const message = (status: number, detail?: unknown) =>
    apiErrorMessage(new HttpErrorResponse({ status, error: { detail } }), 'fallback');

  it('never exposes server error details', () => {
    expect(message(500, 'stack trace')).toContain('indisponible');
    expect(message(0)).toContain('indisponible');
  });

  it('shows validation details returned by the API', () => {
    expect(message(400, 'Date invalide')).toBe('Date invalide');
    expect(message(409, 'Créneau occupé')).toBe('Créneau occupé');
  });

  it('uses the fallback without a usable detail', () => {
    expect(message(400, { nested: true })).toBe('fallback');
    expect(apiErrorMessage(new Error('internal'), 'fallback')).toBe('fallback');
  });
});
