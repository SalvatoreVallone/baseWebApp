import { describe, expect, it } from 'vitest';

import { escapeHtmlParams } from './escape-html';

describe('escapeHtmlParams (B9b)', () => {
  it('should turn names into text, also inside a list, and leave the rest', () => {
    expect(escapeHtmlParams({ name: `<b>"A" & 'B'</b>`, roles: ['<i>', 'C'], count: 3 })).toEqual({
      name: '&lt;b&gt;&quot;A&quot; &amp; &#39;B&#39;&lt;/b&gt;',
      roles: ['&lt;i&gt;', 'C'],
      count: 3,
    });
    expect(escapeHtmlParams(undefined)).toBeUndefined();
  });

  it.each(['<b>Capo</b>', '<img src=x onerror=alert(1)>', 'Sala & bar', '&lt;b&gt;'])('should show %s as it was written', name => {
    const alert = document.createElement('pre');
    alert.innerHTML = escapeHtmlParams({ name })!.name as string;

    expect(alert.textContent).toBe(name);
    expect(alert.children).toHaveLength(0);
  });
});
