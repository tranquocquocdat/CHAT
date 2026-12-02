import assert from 'node:assert/strict';
import { stat } from 'node:fs/promises';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

for (const name of ['amount-vein.svg', 'amount-vein-stroke.svg']) {
  assert.ok((await stat(`frontend/public/assets/figma-sami/${name}`)).size > 0);
}
const browser = await chromium.launch({
  executablePath: process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
try {
  for (const width of [375, 1440]) {
    const page = await browser.newPage({ viewport: { width, height: width === 375 ? 812 : 1000 } });
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    await page.locator('.chat-launcher').click();
    await page.locator('.composer textarea:not(:disabled)').waitFor();
    const textarea = page.getByRole('textbox', { name: 'Tin nhắn cho Sami' });
    const responseForSend = () => page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname.endsWith('/messages'),
    { timeout: 30000 });
    async function send(text) {
      await textarea.fill(text);
      const waiting = responseForSend();
      await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
      const response = await waiting;
      assert.equal(response.status(), 200);
      return response.json();
    }
    const first = await send('Nạp tiền điện thoại');
    const draft = first.messages[1].draft;
    assert.equal(draft.taskType, 'mobile.topup');
    assert.equal(draft.amount, null);
    assert.equal(draft.phoneNumber, null);
    assert.deepEqual(draft.missingFields, ['phone_number', 'amount']);
    assert.ok(first.messages[1].text.includes('Sami cần thêm thông tin:'));
    assert.equal(await page.locator('.draft-requirements, .amount-picker').count(), 0);
    await page.evaluate(() => document.fonts.ready);
    await page.locator('.chat-panel').screenshot({ path: `.local/figma-topup-missing-${width}.png` });
    const phone = await send('Nạp vào số điện thoại 0981234567');
    assert.equal(phone.messages[1].draft.draftId, draft.draftId);
    assert.equal(phone.messages[1].draft.amount, null);
    assert.deepEqual(phone.messages[1].draft.missingFields, ['amount']);
    const card = page.locator('.amount-picker');
    await card.waitFor();
    await card.locator('img').evaluateAll(images => Promise.all(images.map(image => image.decode())));
    const geometry = await card.evaluate(element => {
      const grid = element.querySelector('.amount-choices');
      return {
        columns: getComputedStyle(grid).gridTemplateColumns.split(' ').length,
        overflow: element.scrollWidth > element.clientWidth,
        buttonHeight: grid.querySelector('button').getBoundingClientRect().height,
        images: [...element.querySelectorAll('img')].map(image => ({
          loaded: image.complete && image.naturalWidth > 0,
          width: parseFloat(getComputedStyle(image).width),
          src: image.getAttribute('src'),
        })),
      };
    });
    assert.equal(geometry.columns, 3);
    assert.equal(geometry.buttonHeight, 56);
    assert.equal(geometry.overflow, false);
    for (const image of geometry.images) {
      assert.ok(image.loaded);
      const expected = image.src.endsWith('amount-vein.svg') ? 180.083 : 165.729;
      assert.ok(Math.abs(image.width - expected) < .03);
    }
    await page.locator('.chat-panel').screenshot({ path: `.local/figma-topup-denominations-${width}.png` });
    let composerObserved = false;
    await page.route('**/sami/v1/chats/*/messages', async route => {
      if (route.request().method() === 'POST') {
        const body = route.request().postDataJSON();
        assert.equal(body.text, 'Nạp 100000 đồng');
        composerObserved = await textarea.inputValue() === body.text;
        assert.equal(await page.locator('.amount-picker').count(), 0);
      }
      await route.continue();
    });
    const waiting = responseForSend();
    await card.getByRole('button', { name: '100.000 đồng (gợi ý)', exact: true }).click();
    const response = await waiting;
    assert.equal(response.status(), 200);
    const result = await response.json();
    const payload = response.request().postDataJSON();
    assert.ok(composerObserved);
    assert.match(payload.clientMessageId, /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/);
    assert.equal(payload.type, 'TEXT');
    assert.equal(result.messages[0].messageId, payload.clientMessageId);
    assert.equal('clientMessageId' in result.messages[0], false);
    const ready = result.messages[1].draft;
    assert.equal(ready.draftId, draft.draftId);
    assert.equal(ready.status, 'PENDING_CONFIRM');
    assert.equal(ready.amount, 100000);
    assert.equal(ready.totalAmount, ready.amount + ready.fee);
    assert.deepEqual(ready.missingFields, []);
    await page.locator('.business-confirmation').waitFor();
    const headers = { Authorization: 'Bearer demo-alice', 'X-LanguageCode': 'vi' };
    const replay = await page.request.post(response.url(), { headers, data: payload });
    assert.equal(replay.status(), 200);
    assert.deepEqual(await replay.json(), result);
    const history = await page.request.get(response.url() + '?limit=2', { headers });
    const historyPage = await history.json();
    assert.equal(historyPage.items.length, 2);
    assert.equal(historyPage.hasMore, true);
    assert.ok(historyPage.nextCursor);
    await page.getByRole('button', { name: 'Quay lại chat', exact: true }).click();
    assert.equal(await page.locator('.amount-picker').count(), 0);
    const closing = page.waitForResponse(r => r.request().method() === 'DELETE');
    await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
    assert.equal((await closing).status(), 204);
    assert.deepEqual(errors, []);
    console.log(JSON.stringify({ width, result: 'PASS', phoneFirst: true, composerObserved, replay: true, history: true, geometry }));
    await page.close();
  }
} finally { await browser.close(); }
