import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const base = process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173';
const browser = await chromium.launch({ executablePath: process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe', headless: true });
try {
  for (const width of [375, 1440]) {
    for (const task of (process.env.SMOKE_TASK ? [process.env.SMOKE_TASK] : ['beneficiary', 'topup'])) {
      const page = await browser.newPage({ viewport: { width, height: 1000 } });
      const errors = [];
      page.on('pageerror', error => errors.push(error.message));
      await page.goto(base);
      if (task === 'beneficiary') await page.locator('#demo-identity').selectOption(process.env.BENEFICIARY_PROFILE || 'duplicate');
      await page.locator('.chat-launcher').click();
      await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill(
        task === 'beneficiary' ? process.env.BENEFICIARY_TEXT || 'Chuyển mẹ 500k' : 'Nạp cho số 0981234567');
      const pending = page.waitForResponse(r => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'), { timeout: 30000 });
      await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
      const response = await pending;
      assert.equal(response.status(), 200);
      const first = await response.json();
      const draft = first.messages[1].draft;
      assert.equal(draft.status, 'PENDING_INPUT');
      assert.equal(await page.locator('.business-confirmation').count(), 0);
      assert.equal(await page.locator('.message-bubble form').count(), 0);
      let choice;
      if (task === 'beneficiary') {
        assert.ok(draft.beneficiaryOptions.length > 1);
        assert.equal(draft.beneficiaryName, null);
        choice = page.locator('.beneficiary-choices button').last();
      } else {
        assert.equal(draft.amount, null);
        assert.ok(draft.amountOptions.includes(draft.defaultAmount));
        assert.ok(!first.messages[1].text.includes('Đủ'));
        choice = page.locator('.amount-choices button.suggested').last();
      }
      await choice.waitFor();
      await page.evaluate(() => document.fonts.ready);
      await page.locator('.chat-panel').screenshot({ path: `.local/figma-choices-${task}-${width}.png` });
      let selectedText;
      await page.route('**/sami/v1/chats/*/messages', async route => {
        if (route.request().method() !== 'POST') return route.continue();
        selectedText = route.request().postDataJSON().text;
        await page.waitForFunction(expected => document.querySelector('textarea[aria-label="Tin nhắn cho Sami"]')?.value === expected, selectedText);
        assert.equal(await page.locator('.draft-choices').count(), 0);
        await route.continue();
      });
      const selected = page.waitForResponse(r => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'));
      await choice.click();
      const result = await selected;
      assert.equal(result.status(), 200);
      const payload = result.request().postDataJSON();
      assert.equal(payload.type, 'TEXT');
      assert.equal(payload.text, selectedText);
      assert.equal(payload.action, undefined);
      const messages = (await result.json()).messages;
      assert.equal(messages[0].text, selectedText);
      assert.equal(messages[0].messageId, payload.clientMessageId);
      assert.equal('clientMessageId' in messages[0], false);
      const ready = messages[1].draft;
      assert.equal(ready.draftId, draft.draftId);
      assert.equal(ready.status, 'PENDING_CONFIRM');
      if (task === 'topup') assert.equal(ready.amount, draft.defaultAmount);
      else assert.equal(ready.beneficiaryOptions.length, 0);
      await page.locator('.business-confirmation').waitFor();
      await page.getByRole('button', { name: 'Quay lại chat', exact: true }).click();
      const historicalChoices = page.locator('.draft-choices button');
      assert.equal(await historicalChoices.count(), 0);
      const closed = page.waitForResponse(r => r.request().method() === 'DELETE' && new URL(r.url()).pathname.includes('/chats/'));
      await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
      assert.equal((await closed).status(), 204);
      assert.deepEqual(errors, []);
      console.log(JSON.stringify({ task, width, result: 'PASS', defaultIsHint: true, composerText: selectedText, automaticTextMessage: true, selectedChoicesHidden: true }));
      await page.close();
    }
  }
} finally { await browser.close(); }
