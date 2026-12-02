import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
try {
  for (const width of [375, 1440]) {
    const page = await browser.newPage({ viewport: { width, height: width === 375 ? 812 : 1000 } });
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.route('**/sami/v1/chats', async (route) => {
      if (route.request().method() !== 'POST') return route.continue();
      await route.fulfill({
        status: 201,
        json: {
          chatId: 'figma-visual-fixture',
          config: { imageEnabled: true, imageLimitBytes: 2097152, textLimit: 500 },
          messages: [
            {
              messageId: 'u',
              role: 'USER',
              createdAt: '2026-11-26T10:00:00Z',
              text: 'Chuyển tiền giúp tôi',
            },
            {
              messageId: 's',
              role: 'SAMI',
              createdAt: '2026-11-26T10:00:01Z',
              draft: null,
              text: 'Sami cần thêm thông tin:\n\n• Số tiền cần chuyển\n• Số tài khoản thụ hưởng\n• Tên ngân hàng thụ hưởng\n\nQuý khách cũng có thể chụp ảnh, gửi ảnh, dán thông tin chuyển tiền vào khung chat. Hoặc nhập thông tin chuyển tiền bên dưới.',
            },
          ],
        },
      });
    });
    await page.route('**/sami/v1/chats/figma-visual-fixture/messages?**', route => route.fulfill({ json: { items: [{ messageId: 'older', role: 'SAMI', createdAt: '2026-11-26T09:59:00Z', text: 'Earlier message', draft: null }], nextCursor: null, hasMore: false } }));
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    await page.locator('.chat-launcher').click();
    await page.locator('.composer textarea:not(:disabled)').waitFor();
    await page.evaluate(() => document.fonts.ready);
    await page
      .locator('.chat-panel img')
      .evaluateAll((images) => Promise.all(images.map((img) => img.decode())));
    const evidence = await page.locator('.chat-panel').evaluate((panel) => ({
      font: getComputedStyle(panel).fontFamily,
      textColor: getComputedStyle(panel.querySelector('.sami-row .message-text')).color,
      overflow: panel.scrollWidth > panel.clientWidth,
      images: [...panel.querySelectorAll('img')].map((img) => ({
        source: img.getAttribute('src'),
        complete: img.complete && img.naturalWidth > 0,
        width: img.getBoundingClientRect().width,
        height: img.getBoundingClientRect().height,
      })),
    }));
    assert.ok(evidence.font.includes('Be Vietnam Pro'));
    assert.equal(evidence.textColor, 'rgb(255, 255, 255)');
    assert.equal(evidence.overflow, false);
    assert.ok(
      evidence.images.every(
        (image) => image.complete && !image.source.startsWith('https://www.figma.com'),
      ),
    );
    const dimensions = {
      'back.svg': 20,
      'plus.svg': 24,
      'mic.svg': 24,
      'transfer.svg': 24,
      'chat-glow.svg': 575,
      'chat-ellipse.svg': 430.266,
    };
    for (const image of evidence.images) {
      const expected = dimensions[image.source.split('/').at(-1)];
      if (expected) assert.ok(Math.abs(image.width - expected) < 0.1, JSON.stringify(image));
    }
    await page.locator('.chat-panel').screenshot({ path: `.local/figma-sami-${width}.png` });
    await page.locator('.history-control button').click();
    await page.getByText('Earlier message', { exact: true }).waitFor();
    assert.equal(await page.locator('.message-row').count(), 3);
    assert.equal(await page.locator('.history-control button').count(), 0);
    assert.deepEqual(errors, []);
    console.log(JSON.stringify({ width, result: 'PASS', ...evidence }));
    await page.close();
  }
} finally {
  await browser.close();
}
