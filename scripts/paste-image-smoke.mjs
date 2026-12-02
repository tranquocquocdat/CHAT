import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const browser = await chromium.launch({ executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe', headless: true });
try {
  const context = await browser.newContext({ permissions: ['clipboard-read', 'clipboard-write'] });
  const page = await context.newPage();
  await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
  await page.locator('.chat-launcher').click();
  const input = page.getByRole('textbox', { name: 'Tin nhắn cho Sami' });
  await input.fill('Ảnh chuyển tiền');
  await page.evaluate(async () => {
    const blob = await (await fetch('/fixtures/vietqr-amount.png')).blob();
    await navigator.clipboard.write([new ClipboardItem({ 'image/png': blob })]);
  });
  await input.press('Control+V');
  await page.locator('.attachment-preview img').waitFor({ timeout: 5000 });
  assert.equal(await input.inputValue(), 'Ảnh chuyển tiền');
  await page.getByRole('button', { name: 'Bỏ ảnh đã chọn' }).click();
  await page.evaluate(() => navigator.clipboard.writeText(' chữ dán'));
  await input.press('End');
  await input.press('Control+V');
  assert.equal(await input.inputValue(), 'Ảnh chuyển tiền chữ dán');
  assert.equal(await page.locator('.attachment-preview').count(), 0);
  const closed = page.waitForResponse(r => r.request().method() === 'DELETE' && new URL(r.url()).pathname.includes('/chats/'));
  await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
  assert.equal((await closed).status(), 204);
  console.log('PASS: Chrome Ctrl+V image preview, existing text preserved, remove image, normal text paste.');
} finally {
  await browser.close();
}
