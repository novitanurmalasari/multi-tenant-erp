import { IdrPipe } from './idr.pipe';

describe('IdrPipe', () => {
  const pipe = new IdrPipe();

  it('formats rupiah with Indonesian grouping', () => {
    expect(pipe.transform(1398600).replace(/\s/g, ' ')).toBe('Rp 1.398.600');
  });

  it('keeps cents only when there are any', () => {
    expect(pipe.transform(13750.06).replace(/\s/g, ' ')).toBe('Rp 13.750,06');
  });

  it('shows nothing for a missing value', () => {
    expect(pipe.transform(null)).toBe('');
  });
});
