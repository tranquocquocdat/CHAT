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
    let messagePosts = 0;
    page.on('request', (request) => {
      if (request.method() === 'POST' && new URL(request.url()).pathname.endsWith('/messages'))
        messagePosts++;
    });
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    for (const task of [
      {
        name: 'transfer',
        start: 'Chuyển mẹ tiền chợ',
        missing: 'Số tiền cần chuyển',
        fill: '500k',
        amount: 500000,
      },
      {
        name: 'topup',
        start: 'Nạp điện thoại cho 0981234567',
        missing: 'Mệnh giá nạp điện thoại',
        fill: '50k',
        amount: 50000,
      },
    ]) {
      await page.locator('.chat-launcher').click();
      await page.locator('.composer textarea:not(:disabled)').waitFor();
      async function send(text) {
        await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill(text);
        const response = page.waitForResponse(
          (r) => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'),
          { timeout: 25000 },
        );
        await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
        const result = await response;
        assert.equal(result.status(), 200);
        return result.json();
      }
      const first = await send(task.start);
      assert.equal(first.messages[1].draft.status, 'PENDING_INPUT');
      assert.ok(first.messages[1].draft.missingFields.length > 0);
      await page.locator('.sami-row .message-text').last().waitFor();
      assert.equal(await page.locator('.topup-slip, .supplement-form').count(), 0);
      if (task.name === 'transfer') {
        assert.equal(await page.locator('.transfer-slip').count(), 0);
        assert.equal(await page.locator('.business-confirmation').count(), 0);
      }
      const filled = await send(task.fill);
      assert.equal(filled.messages[1].draft.amount, task.amount);
      assert.equal(filled.messages[1].draft.draftId, first.messages[1].draft.draftId);
      const destination = page.locator('.business-confirmation');
      await destination.waitFor();
      await page.evaluate(() => document.fonts.ready);
      await destination.screenshot({ path: `.local/figma-review-${task.name}-${width}.png` });
      if (task.name === 'transfer') {
        await page.getByRole('button', { name: 'Sửa người thụ hưởng hoặc số tiền', exact: true }).click();
        await page.getByLabel('Số tiền (VND)', { exact: true }).fill('600000');
        const edited = page.waitForResponse(r => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/messages'));
        await page.getByRole('button', { name: 'Kiểm tra thay đổi', exact: true }).click();
        const result = await edited;
        assert.equal(result.status(), 200);
        assert.equal((await result.json()).messages[1].draft.amount, 600000);
        await page.getByText('600.000', { exact: false }).waitFor();
        await destination.waitFor();
      }
      await page.evaluate(() => document.fonts.ready);
      await destination
        .locator('img')
        .evaluateAll((images) => Promise.all(images.map((image) => image.decode())));
      const visual = await destination.evaluate((panel) => ({
        overflow: panel.scrollWidth > panel.clientWidth,
        images: [...panel.querySelectorAll('img')].map((image) => ({
          source: image.getAttribute('src'),
          loaded: image.complete && image.naturalWidth > 0,
          width: image.getBoundingClientRect().width,
        })),
      }));
      assert.equal(visual.overflow, false);
      assert.ok(visual.images.every((image) => image.loaded));
      for (const [name, expected] of [
        [task.name === 'transfer' ? 'transfer-background.svg' : 'confirmation-bg.svg', 375],
        [task.name === 'transfer' ? 'back.svg' : 'confirmation-close.svg', task.name === 'transfer' ? 20 : 24],
        ['confirmation-glow.svg', 501.663],
      ].filter(([name]) => task.name !== 'transfer' || name !== 'confirmation-glow.svg')) {
        const image = visual.images.find((image) => image.source.endsWith(name));
        assert.ok(image && Math.abs(image.width - expected) < 0.1, JSON.stringify(image));
      }
      await destination.screenshot({ path: `.local/confirmation-${task.name}-${width}.png` });
      const beforeConfirm = messagePosts;
      await page.getByRole('button', { name: 'Xác nhận thông tin (demo)', exact: true }).click();
      await page.getByText('Đã xác nhận thông tin demo.', { exact: true }).waitFor();
      assert.equal(
        messagePosts,
        beforeConfirm,
        'Demo confirm must not call Chat or execute a payment',
      );
      await page.getByRole('button', { name: 'Quay lại chat', exact: true }).click();
      await page.locator('.composer textarea:not(:disabled)').waitFor();
      if (task.name === 'transfer') assert.equal(await page.locator('.transfer-slip').count(), 0);
      if (task.name === 'transfer')
        await page.getByRole('button', { name: 'Mở màn chuyển tiền', exact: true }).click();
      else await page.locator('.continue-business').last().click();
      await destination.waitFor();
      assert.equal(messagePosts, beforeConfirm, 'Reopening confirmation is local navigation');
      await page.getByRole('button', { name: 'Đóng màn xác nhận', exact: true }).click();
      const closed = page.waitForResponse(
        (r) => r.request().method() === 'DELETE' && new URL(r.url()).pathname.includes('/chats/'),
      );
      await page.getByRole('button', { name: 'Kết thúc và đóng phiên Sami' }).click();
      assert.equal((await closed).status(), 204);
      console.log(
        JSON.stringify({
          width,
          task: task.name,
          missingFields: true,
          autoHandoff: true,
          localDemoConfirm: true,
          reopen: true,
          result: 'PASS',
        }),
      );
    }
    assert.deepEqual(errors, []);
    await page.close();
  }
} finally {
  await browser.close();
}
