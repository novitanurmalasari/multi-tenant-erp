import { TestBed } from '@angular/core/testing';

import { IconComponent, initials } from './icon.component';

describe('initials', () => {
  it('uses the first letters of the first two words', () => {
    expect(initials('Demo Admin')).toBe('DA');
    expect(initials('Studio Kreatif Nusantara')).toBe('SK');
  });

  it('skips company prefixes so the letters say something', () => {
    expect(initials('PT Sinar Kantor')).toBe('SK');
    expect(initials('CV. Sumber Rejeki')).toBe('SR');
    expect(initials('Toko Maju Jaya')).toBe('MJ');
  });

  it('copes with one word, extra spaces and nothing at all', () => {
    expect(initials('  budi  ')).toBe('B');
    expect(initials('')).toBe('?');
    expect(initials(null)).toBe('?');
  });
});

describe('IconComponent', () => {
  it('draws the chosen icon and hides it from screen readers', () => {
    const fixture = TestBed.createComponent(IconComponent);
    fixture.componentRef.setInput('name', 'plus');
    fixture.detectChanges();
    const host: HTMLElement = fixture.nativeElement;
    expect(host.getAttribute('aria-hidden')).toBe('true');
    expect(host.querySelector('path')?.getAttribute('d')).toBe('M12 5v14M5 12h14');
  });
});
