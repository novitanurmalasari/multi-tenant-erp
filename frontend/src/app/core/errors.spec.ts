import { HttpErrorResponse } from '@angular/common/http';

import { errorMessage } from './errors';

describe('errorMessage', () => {
  it('uses the problem detail from the backend', () => {
    const error = new HttpErrorResponse({ status: 422, error: { detail: 'Not enough stock for KB-01' } });
    expect(errorMessage(error)).toBe('Not enough stock for KB-01');
  });

  it('lists field errors of a failed validation', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: { detail: 'Request validation failed', errors: { email: 'must be a well-formed email address' } },
    });
    expect(errorMessage(error)).toBe('email: must be a well-formed email address');
  });

  it('explains an unreachable server', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 0 }))).toContain('cannot be reached');
  });
});
