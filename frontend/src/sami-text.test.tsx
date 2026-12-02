import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { SamiText } from './SamiText';

describe('Sami message presentation', () => {
  it('renders missing fields as a list and highlights image instructions', () => {
    const html = renderToStaticMarkup(<SamiText text={'Sami cần thêm thông tin:\n\n- Số tiền\n- Ngân hàng\n\nQuý khách có thể gửi ảnh.'} />);
    expect(html).toContain('<ul><li>Số tiền</li><li>Ngân hàng</li></ul>');
    expect(html).toContain('<strong>gửi ảnh</strong>');
  });

  it('keeps server text escaped rather than interpreting HTML', () => {
    const html = renderToStaticMarkup(<SamiText text={'<img src=x onerror=alert(1)>'} />);
    expect(html).not.toContain('<img');
    expect(html).toContain('&lt;img');
  });
});
