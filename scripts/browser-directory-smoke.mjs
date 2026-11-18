import assert from 'node:assert/strict';
import { mkdir } from 'node:fs/promises';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
await mkdir(new URL('../.local', import.meta.url), { recursive: true });
const cases = [];
try {
  for (const viewport of [
    { width: 1440, height: 1000 },
    { width: 390, height: 844 },
  ]) {
    const context = await browser.newContext({
      viewport,
      permissions: ['clipboard-read', 'clipboard-write'],
    });
    const page = await context.newPage();
    page.setDefaultTimeout(7000);
    const errors = [];
    page.on('pageerror', (e) => errors.push(e.message));
    await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5173');
    const directory = page.getByRole('region', { name: 'Người thụ hưởng và ngân hàng demo' });
    await directory.waitFor();
    await directory.getByRole('button', { name: 'Người thụ hưởng (8)', exact: true }).waitFor();
    const search = directory.getByRole('searchbox', { name: 'Tìm trong danh sách demo' });
    await search.fill('me');
    await directory.getByText('NGUYEN THI MAI', { exact: true }).waitFor();
    await directory.getByRole('button', { name: 'Sao chép STK của Mẹ tại VietinBank' }).click();
    assert.equal(await page.evaluate(() => navigator.clipboard.readText()), '107870001234');
    await directory.getByRole('status').getByText('Đã sao chép số tài khoản.').waitFor();
    await search.fill('Anh Nam');
    assert.equal(await directory.locator('.directory-recipient').count(), 2);
    await search.fill('0123456789');
    await directory.getByRole('button', { name: 'Sao chép STK của Cường tại Vietcombank' }).click();
    assert.equal(await page.evaluate(() => navigator.clipboard.readText()), '0123456789');
    await search.fill('no-match-for-demo');
    await directory.getByText('Không tìm thấy kết quả phù hợp.').waitFor();
    await directory.getByRole('button', { name: 'Ngân hàng (23)', exact: true }).click();
    await search.fill('ngoai thuong');
    await directory.getByText('Vietcombank', { exact: true }).waitFor();
    await directory.getByRole('button', { name: 'Sao chép mã Vietcombank' }).click();
    assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'VCB');
    await search.fill('EWDEMO');
    await directory.getByText('Chưa hỗ trợ chuyển khoản', { exact: true }).waitFor();
    await search.fill('');
    await directory.scrollIntoViewIfNeeded();
    await directory.screenshot({ path: `.local/directory-${viewport.width}-banks.png` });
    assert.equal(
      await page.evaluate(() => document.documentElement.scrollWidth > innerWidth),
      false,
      'Page must not overflow horizontally',
    );
    await page.locator('.demo-controls select').selectOption('empty');
    await directory.getByRole('button', { name: 'Người thụ hưởng (0)', exact: true }).waitFor();
    await directory.getByText('Hồ sơ này chưa lưu người thụ hưởng.').waitFor();
    await page.locator('.demo-controls select').selectOption('duplicate');
    await directory.getByRole('button', { name: 'Người thụ hưởng (9)', exact: true }).waitFor();
    await search.fill('Mẹ');
    assert.equal(await directory.locator('.directory-recipient').count(), 2);
    await search.fill('');
    await directory.scrollIntoViewIfNeeded();
    await directory.screenshot({ path: `.local/directory-${viewport.width}-beneficiaries.png` });
    assert.deepEqual(errors, []);
    cases.push({
      width: viewport.width,
      load: true,
      search: true,
      exact_copy: true,
      unsupported_bank: true,
      profile_isolation: true,
    });
    await context.close();
  }
  console.log(JSON.stringify({ result: 'PASS', cases }));
} finally {
  await browser.close();
}
