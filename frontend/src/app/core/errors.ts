import { HttpErrorResponse } from '@angular/common/http';

import { Problem } from './models';

/** A message a person can act on, taken from the backend's problem details when there are any. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'The server cannot be reached. Check that the backend is running.';
    }
    const problem = error.error as Problem | null;
    if (problem?.errors) {
      return Object.entries(problem.errors)
        .map(([field, message]) => `${field}: ${message}`)
        .join(' · ');
    }
    if (problem?.detail) {
      return problem.detail;
    }
  }
  return 'Something went wrong. Please try again.';
}
