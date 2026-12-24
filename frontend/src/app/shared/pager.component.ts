import { Component, input, output } from '@angular/core';

import { Page } from '../core/models';

@Component({
  selector: 'app-pager',
  template: `
    @if (page(); as p) {
      @if (p.totalPages > 1) {
        <nav class="pager" aria-label="Pages">
          <button type="button" class="btn btn-ghost" [disabled]="p.page === 0" (click)="go.emit(p.page - 1)">Previous</button>
          <span>Page {{ p.page + 1 }} of {{ p.totalPages }}</span>
          <button type="button" class="btn btn-ghost" [disabled]="p.page + 1 >= p.totalPages" (click)="go.emit(p.page + 1)">Next</button>
        </nav>
      }
    }
  `,
})
export class PagerComponent {
  readonly page = input<Page<unknown> | null>(null);
  readonly go = output<number>();
}
