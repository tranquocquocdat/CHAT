import assert from 'node:assert/strict';
import { mkdir } from 'node:fs/promises';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const base = process.env.CHAT_API_BASE_URL || 'http://127.0.0.1:8080';
const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
const context = await browser.newContext({ viewport: { width: 1440, height: 1000 } });
let chat;
try {
  const page = await context.newPage();
  page.setDefaultTimeout(10000);
  const errors = [];
  page.on('pageerror', (error) => errors.push(error.message));
  await page.goto(`${base}/swagger-ui/index.html`);
  await page.locator('.opblock').nth(4).waitFor();
  assert.equal(await page.locator('.opblock').count(), 5);
  await page.getByRole('button', { name: 'Authorize', exact: true }).click();
  const dialog = page.locator('.dialog-ux');
  await dialog.locator('input').fill('demo-alice');
  await dialog.getByRole('button', { name: 'Apply credentials', exact: true }).click();
  await dialog.getByRole('button', { name: 'Close', exact: true }).click();
  const open = page.locator('.opblock-post').filter({
    has: page.locator('.opblock-summary-path[data-path="/sami/v1/chats"]'),
  });
  await open.locator('.opblock-summary').click();
  await open.getByRole('button', { name: 'Try it out', exact: true }).click();
  const responsePromise = page.waitForResponse(
    (response) =>
      response.url() === `${base}/sami/v1/chats` && response.request().method() === 'POST',
  );
  await open.getByRole('button', { name: 'Execute', exact: true }).click();
  const response = await responsePromise;
  assert.equal(response.status(), 201);
  chat = (await response.json()).chat_id;
  assert.ok(chat);
  assert.deepEqual(errors, []);
  await mkdir(new URL('../.local', import.meta.url), { recursive: true });
  await page.screenshot({
    path: new URL('../.local/swagger-ui.png', import.meta.url).pathname.replace(
      /^\/([A-Za-z]:)/,
      '$1',
    ),
    fullPage: true,
  });
  console.log(
    JSON.stringify({
      result: 'PASS',
      operations: 5,
      authorize: true,
      execute_open_chat: 201,
      page_errors: 0,
    }),
  );
} finally {
  if (chat) {
    const closed = await context.request.delete(`${base}/sami/v1/chats/${chat}`, {
      headers: { Authorization: 'Bearer demo-alice' },
    });
    assert.equal(closed.status(), 204);
  }
  await context.close();
  await browser.close();
}
