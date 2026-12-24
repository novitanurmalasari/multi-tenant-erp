import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type IconName =
  | 'home' | 'invoice' | 'box' | 'people' | 'team' | 'pulse' | 'building'
  | 'key' | 'logout' | 'plus' | 'chevron';

/** Small line icons drawn for this app (24×24, stroke = currentColor), so no icon font or extra library is needed. */
@Component({
  selector: 'app-icon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'icon', 'aria-hidden': 'true' },
  template: `
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
      @switch (name()) {
        @case ('home') { <path d="M3 11.5 12 4l9 7.5" /><path d="M5.5 10v10h13V10" /><path d="M10 20v-5.5h4V20" /> }
        @case ('invoice') { <path d="M6 3h9l4 4v14H6z" /><path d="M15 3v4h4" /><path d="M9.5 12h6M9.5 16h4" /> }
        @case ('box') { <path d="m3.5 7.5 8.5-4 8.5 4-8.5 4z" /><path d="M3.5 7.5v9l8.5 4 8.5-4v-9" /><path d="M12 11.5v9" /> }
        @case ('people') {
          <circle cx="9" cy="8.5" r="3.2" /><path d="M3 20c.4-3.4 2.9-5.6 6-5.6s5.6 2.2 6 5.6" />
          <path d="M15.5 5.6a3 3 0 0 1 0 5.8M17.8 14.6c1.8.8 2.9 2.7 3.2 5.4" />
        }
        @case ('team') {
          <path d="M12 3.5 19.5 6v5.6c0 4.3-3.1 7.7-7.5 8.9-4.4-1.2-7.5-4.6-7.5-8.9V6z" />
          <circle cx="12" cy="10" r="2.2" /><path d="M8.6 16.2c.8-1.5 2-2.3 3.4-2.3s2.6.8 3.4 2.3" />
        }
        @case ('pulse') { <path d="M3 12h4l2.5-6 5 12 2.5-6h4" /> }
        @case ('building') {
          <path d="M4 21V5.5L12 3v18M12 9h8v12M3 21h18" /><path d="M7.5 8h1.5M7.5 12h1.5M7.5 16h1.5M15.5 13h1.5M15.5 17h1.5" />
        }
        @case ('key') { <circle cx="8" cy="15" r="4" /><path d="m11 12 8.5-8.5M16.5 6.5l2.5 2.5M14.5 8.5l2 2" /> }
        @case ('logout') { <path d="M10 4H5v16h5" /><path d="m15 8 4 4-4 4M19 12H9.5" /> }
        @case ('plus') { <path d="M12 5v14M5 12h14" /> }
        @case ('chevron') { <path d="m9.5 6 6 6-6 6" /> }
      }
    </svg>
  `,
})
export class IconComponent {
  readonly name = input.required<IconName>();
}

/** "PT Sinar Kantor" → "SK", "Demo Admin" → "DA": skips company prefixes so the letters mean something. */
export function initials(name: string | null | undefined): string {
  const words = (name ?? '').replace(/^(PT|CV|UD|Toko)\.?\s+/i, '').split(/\s+/).filter(Boolean);
  return words.slice(0, 2).map((w) => w[0]!.toUpperCase()).join('') || '?';
}
