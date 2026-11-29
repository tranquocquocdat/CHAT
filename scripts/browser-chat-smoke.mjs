import assert from 'node:assert/strict';
import { mkdir } from 'node:fs/promises';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

// Chrome uses a temporary profile. This test never connects to a personal browser session.
const base = process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173';
const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
await mkdir(new URL('../.local', import.meta.url), { recursive: true });
const results = [];
const pages = [];
async function closeChat(page) {
  const close = page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' });
  if (await close.count()) {
    const response = page.waitForResponse(
      (r) => r.request().method() === 'DELETE' && new URL(r.url()).pathname.includes('/chats/'),
      { timeout: 10000 },
    );
    await close.click();
    await response;
  }
}
try {
  for (const viewport of [
    { width: 1440, height: 900 },
    { width: 390, height: 844 },
  ]) {
    const page = await browser.newPage({ viewport });
    pages.push(page);
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    async function open(profile) {
      await page.locator('.demo-controls select').selectOption(profile);
      await page.locator('.chat-launcher').click();
      await page.waitForFunction(
        () => document.querySelector('.composer textarea')?.disabled === false,
      );
    }
    async function submit(action) {
      const count = await page.locator('.sami-row').count();
      const response = page.waitForResponse(
        (r) => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'),
        { timeout: 25000 },
      );
      await action();
      const result = await response;
      assert.equal(result.status(), 200);
      const body = await result.json();
      if (body.messages[1]?.draft?.status === 'PENDING_CONFIRM') {
        await page.locator('.business-confirmation').waitFor();
        await page.getByRole('button', { name: 'Quay lại chat để sửa', exact: true }).click();
      }
      await page.waitForFunction(
        (previous) =>
          document.querySelector('.composer textarea')?.disabled === false &&
          document.querySelectorAll('.sami-row').length > previous,
        count,
      );
      return body;
    }
    async function send(text) {
      return submit(async () => {
        await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill(text);
        await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
      });
    }
    async function visibleReply(name, expected) {
      const measured = await page.evaluate(() => {
        const list = document.querySelector('.chat-messages'),
          row = [...document.querySelectorAll('.sami-row')].at(-1),
          text = row?.querySelector('.message-text');
        const clip = list.getBoundingClientRect(),
          rect = text?.getBoundingClientRect();
        return {
          text: text?.textContent,
          visible: !!rect && rect.top >= clip.top && rect.bottom <= clip.bottom,
          top: rect?.top,
          bottom: rect?.bottom,
          clip_top: clip.top,
          clip_bottom: clip.bottom,
        };
      });
      await page
        .locator('.chat-panel')
        .screenshot({ path: `.local/chat-${viewport.width}-${name}.png` });
      assert.ok(measured.text?.includes(expected), JSON.stringify(measured));
      assert.ok(measured.visible, `Reply is clipped: ${JSON.stringify(measured)}`);
      results.push({ width: viewport.width, case: name, question_visible: true });
    }
    await page.goto(base);
    await open('alice');
    const first = await send('Chuyển mẹ tiền chợ');
    assert.equal(first.messages[1].draft.status, 'PENDING_INPUT');
    await visibleReply('missing-amount', 'chuyển bao nhiêu');
    assert.equal(
      await page.locator('.sami-row').last().locator('.supplement-form').count(),
      1,
      'Amount can be supplied through chat or the draft form',
    );
    const ready = await send('500k');
    assert.equal(ready.messages[1].draft.status, 'PENDING_CONFIRM');
    await visibleReply('ready', 'kiểm tra');
    await closeChat(page);
    await open('empty');
    await send('Chuyển tiền');
    await visibleReply('missing-bank', 'ngân hàng nào');
    await submit(async () => {
      const form = page.locator('.sami-row').last().locator('.supplement-form');
      await form.getByLabel('Ngân hàng nhận').selectOption('970436');
      await form.getByRole('button', { name: 'Gửi thông tin bổ sung' }).click();
    });
    await visibleReply('missing-account', 'số tài khoản');
    assert.deepEqual(errors, []);
    await closeChat(page);
    await page.close();
  }
  console.log(JSON.stringify({ result: 'PASS', cases: results }));
} finally {
  for (const page of pages) if (!page.isClosed()) await closeChat(page).catch(() => {});
  await browser.close();
}
