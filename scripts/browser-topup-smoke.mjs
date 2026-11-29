import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
try {
  for (const viewport of [
    { width: 1440, height: 1000 },
    { width: 390, height: 844 },
  ]) {
    const page = await browser.newPage({ viewport });
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    await page.locator('.chat-launcher').click();
    await page.waitForFunction(
      () => document.querySelector('.composer textarea')?.disabled === false,
    );
    async function submit(action) {
      const response = page.waitForResponse(
        (r) => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'),
        { timeout: 25000 },
      );
      await action();
      const r = await response;
      assert.equal(r.status(), 200);
      const body = await r.json();
      if (body.messages[1]?.draft?.status === 'PENDING_CONFIRM') {
        await page.locator('.business-confirmation').waitFor();
        await page.getByRole('button', { name: 'Quay lại chat để sửa', exact: true }).click();
      }
      await page.waitForFunction(
        () => document.querySelector('.composer textarea')?.disabled === false,
      );
      return body;
    }
    await submit(async () => {
      await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill('Nạp cho số 0981234567');
      await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
    });
    const filled = await submit(async () => {
      await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill('50k');
      await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
    });
    assert.equal(filled.messages[1].draft.status, 'PENDING_CONFIRM');
    const slip = page.locator('.topup-slip').last();
    await slip.getByText('Đủ thông tin', { exact: true }).waitFor();
    await slip.getByText('Chỉnh sửa thông tin', { exact: true }).click();
    await slip.getByLabel('Số điện thoại', { exact: true }).fill('0912345678');
    await slip.locator('select').selectOption('source-reserve');
    const edited = await submit(() =>
      slip.getByRole('button', { name: 'Cập nhật phiếu', exact: true }).click(),
    );
    assert.equal(edited.messages[1].draft.phone_number, '0912345678');
    assert.equal(edited.messages[1].draft.status, 'PENDING_CONFIRM');
    const active = page.locator('.topup-slip').last();
    await active.getByText('VinaPhone', { exact: true }).waitFor();
    await active.scrollIntoViewIfNeeded();
    await page.locator('.chat-panel').screenshot({ path: `.local/topup-${viewport.width}.png` });
    assert.equal(
      await page.evaluate(() => document.documentElement.scrollWidth > innerWidth),
      false,
    );
    assert.deepEqual(errors, []);
    const close = page.waitForResponse(
      (r) => r.request().method() === 'DELETE' && r.url().includes('/chats/'),
    );
    await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
    await close;
    await page.close();
    console.log(
      `Chrome ${viewport.width}: phone, text amount, edit, source account and render passed`,
    );
  }
} finally {
  await browser.close();
}
