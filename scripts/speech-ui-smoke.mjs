import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';
const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
try {
  for (const width of [375, 1440]) {
    const page = await browser.newPage({ viewport: { width, height: 900 } });
    await page.addInitScript(() => {
      window.webkitSpeechRecognition = class {
        start() {
          window.testSpeech = this;
          window.lateSpeechResult = this.onresult;
        }
        stop() {
          this.onresult?.({ results: [[{ transcript: 'chuyển mẹ 500k' }]] });
          this.onend?.();
        }
        abort() {
          window.speechAborted = true;
        }
      };
      window.SpeechRecognition = window.webkitSpeechRecognition;
    });
    const posted = [];
    await page.route('**/sami/v1/chats', (route) =>
      route.fulfill({
        status: 201,
        json: {
          chat_id: 'voice-demo',
          messages: [
            {
              message_id: 'welcome',
              sequence: 1,
              role: 'SAMI',
              text: 'Xin chào',
              draft: null,
              created_at: new Date().toISOString(),
            },
          ],
        },
      }),
    );
    await page.route('**/sami/v1/chats/voice-demo', (route) => route.fulfill({ status: 204 }));
    await page.route('**/sami/v1/chats/voice-demo/messages', async (route) => {
      if (route.request().method() !== 'POST')
        return route.fulfill({ json: { items: [], has_more: false, next_cursor: null } });
      const body = route.request().postDataJSON();
      posted.push(body);
      await route.fulfill({
        json: {
          chat_id: 'voice-demo',
          messages: [
            {
              message_id: 'user',
              sequence: 2,
              role: 'USER',
              client_msg_id: body.client_msg_id,
              text: body.text,
              created_at: new Date().toISOString(),
            },
            {
              message_id: 'reply',
              sequence: 3,
              role: 'SAMI',
              text: 'Đã nhận',
              draft: null,
              created_at: new Date().toISOString(),
            },
          ],
        },
      });
    });
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    await page.locator('.chat-launcher').click();
    const text = page.getByRole('textbox', { name: 'Tin nhắn cho Sami' });
    await page.locator('.composer textarea:not(:disabled)').waitFor();
    await page.getByRole('button', { name: 'Nhập bằng giọng nói', exact: true }).click();
    assert.equal(await text.isDisabled(), true);
    await page.evaluate(() => {
      if (window.testSpeech.lang !== 'vi-VN') throw Error('wrong recognition language');
      window.testSpeech.onresult({ results: [[{ transcript: 'chuyển mẹ' }]] });
      window.testSpeech.onresult({ results: [[{ transcript: 'chuyển mẹ 500k' }]] });
    });
    await page.waitForFunction(() => document.querySelector('.composer textarea')?.value === 'chuyển mẹ 500k');
    assert.equal(await text.inputValue(), 'chuyển mẹ 500k');
    assert.equal(posted.length, 0, 'Recognition must not auto-send');
    await page.evaluate(() => window.testSpeech.onend?.());
    await page.getByText('Đã nhận', { exact: true }).waitFor();
    assert.equal(posted.length, 1);
    assert.equal(posted[0].type, 'TEXT');
    assert.equal(posted[0].text, 'chuyển mẹ 500k');
    await page.getByRole('button', { name: 'Nhập bằng giọng nói', exact: true }).click();
    await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
    await page.locator('.chat-launcher').click();
    await page.locator('.composer textarea:not(:disabled)').waitFor();
    await page.evaluate(() =>
      window.lateSpeechResult?.({ results: [[{ transcript: 'stale speech' }]] }),
    );
    assert.equal(await text.inputValue(), '');
    assert.equal(await page.evaluate(() => window.speechAborted), true);
    await page.getByRole('button', { name: 'Nhập bằng giọng nói', exact: true }).click();
    await page.evaluate(() => window.testSpeech.onerror({ error: 'not-allowed' }));
    await page.getByRole('alert').filter({ hasText: 'chưa cho phép' }).waitFor();
    await text.fill('vẫn nhập được');
    await page.evaluate(() => {
      delete window.webkitSpeechRecognition;
      delete window.SpeechRecognition;
    });
    await page.getByRole('button', { name: 'Nhập bằng giọng nói', exact: true }).click();
    await page.getByRole('alert').filter({ hasText: 'chưa hỗ trợ' }).waitFor();
    assert.equal(await text.inputValue(), 'vẫn nhập được');
    await page.locator('.chat-panel').screenshot({ path: `.local/speech-${width}.png` });
    console.log(
      JSON.stringify({
        width,
        result: 'PASS',
        mockedRecognition: true,
        automaticSendOnRecognitionEnd: true,
        lateResultIgnored: true,
        permissionError: true,
        unsupported: true,
      }),
    );
    await page.close();
  }
} finally {
  await browser.close();
}
