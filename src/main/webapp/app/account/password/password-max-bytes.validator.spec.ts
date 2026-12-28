import { describe, expect, it } from 'vitest';
import { FormControl } from '@angular/forms';

import { passwordMaxBytes } from './password-max-bytes.validator';

describe('passwordMaxBytes', () => {
  const validate = (value: string): unknown => passwordMaxBytes(new FormControl(value, { nonNullable: true }));

  it.each(['', 'a'.repeat(72), 'è'.repeat(36), '😀'.repeat(18)])('should accept up to 72 bytes', value => {
    expect(validate(value)).toBeNull();
  });

  it.each([
    ['a'.repeat(73), 73],
    ['è'.repeat(37), 74],
    ['😀'.repeat(19), 76],
  ])('should reject more than 72 bytes', (value, actualLength) => {
    expect(validate(value)).toEqual({ maxlength: { requiredLength: 72, actualLength } });
  });
});
