import { Pipe, PipeTransform } from '@angular/core';

const formatter = new Intl.NumberFormat('id-ID', {
  style: 'currency',
  currency: 'IDR',
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

/** Formats an amount as Indonesian rupiah, e.g. "Rp 1.398.600". */
@Pipe({ name: 'idr' })
export class IdrPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    return value === null || value === undefined ? '' : formatter.format(value);
  }
}
