import assert from 'node:assert/strict';
import { chromium } from '../.cache/browser-check/node_modules/playwright-core/index.mjs';

const browser = await chromium.launch({
  executablePath:
    process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
try {
  const page = await browser.newPage({ viewport: { width: 375, height: 812 } });
  const errors = [];
  const posted = [];
  page.on('pageerror', (error) => errors.push(error.message));
  page.on('console', (message) => {
    if (message.type() === 'error') console.error(message.text());
  });
  await page.route('**/sami/v1/demo/catalog', (route) =>
    route.fulfill({
      json: {
        dataset: 'sacompay',
        banks: [
          {
            code: '970436',
            provider_code: 'VCB',
            name: 'Vietcombank',
            description: 'VCB',
            supported: true,
          },
        ],
        beneficiaries: [],
        accounts: [{ ref: 'source-demo', display: 'SacomPay 6789', balance: 20000000 }],
      },
    }),
  );
  await page.route('**/sami/v1/chats', (route) =>
    route.fulfill({
      status: 201,
      json: {
        chat_id: 'edit-demo',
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
  await page.route('**/sami/v1/chats/edit-demo/messages', async (route) => {
    const body = route.request().postDataJSON();
    posted.push(body);
    const changed = posted.length > 1;
    const draft = {
      task_type: 'transfer.domestic',
      draft_id: 'draft-edit',
      version: changed ? 2 : 1,
      status: 'PENDING_CONFIRM',
      source_account: { ref: 'source-demo', display: 'SacomPay 6789' },
      target_bank: { code: changed ? '970436' : '970422', name: changed ? 'Vietcombank' : 'MB' },
      target_account: changed ? '0601000888999' : '0000123456',
      beneficiary_name: changed ? 'TRUONG DAI HOC ABC' : 'TRAN THI MAI',
      amount: changed ? 600000 : 500000,
      transfer_content: 'Tien cho',
      missing_fields: [],
    };
    const id = posted.length;
    await route.fulfill({
      status: 200,
      json: {
        chat_id: 'edit-demo',
        messages: [
          {
            message_id: `user-${id}`,
            sequence: id * 2,
            role: 'USER',
            client_msg_id: body.client_msg_id,
            text: body.type === 'ACTION' ? 'Cập nhật phiếu' : body.text,
            created_at: new Date().toISOString(),
          },
          {
            message_id: `sami-${id}`,
            sequence: id * 2 + 1,
            role: 'SAMI',
            text: 'Bạn kiểm tra phiếu nhé.',
            draft,
            created_at: new Date().toISOString(),
          },
        ],
      },
    });
  });
  await page.route('**/sami/v1/chats/edit-demo', (route) => route.fulfill({ status: 204 }));
  await page.goto(process.env.CHAT_UI_BASE_URL || 'http://127.0.0.1:5174');
  await page.locator('.chat-launcher').click();
  await page.locator('.composer textarea:not(:disabled)').waitFor();
  await page.getByRole('textbox', { name: 'Tin nhắn cho Sami' }).fill('Chuyển tiền');
  await page.getByRole('button', { name: 'Gửi tin nhắn', exact: true }).click();
  const confirmation = page.locator('.business-confirmation');
  try {
    await confirmation.waitFor({ timeout: 5000 });
  } catch {
    console.error('posted', JSON.stringify(posted), 'pageErrors', JSON.stringify(errors));
    console.error((await page.locator('body').innerText()).slice(-1500));
    throw new Error('Chat did not show the confirmation view.');
  }
  await page.locator('.business-edit-form select').nth(1).selectOption('970436');
  await page.locator('.business-edit-form input').nth(0).fill('0601000888999');
  await page.locator('.business-edit-form input').nth(1).fill('600000');
  await page.getByRole('button', { name: 'Kiểm tra thay đổi', exact: true }).click();
  await page.getByText('600.000', { exact: false }).waitFor();
  assert.equal(posted.length, 2);
  assert.equal(posted[1].type, 'ACTION');
  assert.deepEqual(posted[1].action.changes, {
    bank_code: '970436',
    account_no: '0601000888999',
    amount: 600000,
  });
  await page.getByText('TRUONG DAI HOC ABC', { exact: true }).waitFor();
  assert.deepEqual(errors, []);
  console.log(
    JSON.stringify({
      result: 'PASS',
      editedRecipient: true,
      editedAmount: true,
      typedAction: true,
      editCount: posted.length - 1,
    }),
  );
  await page.close();
} finally {
  await browser.close();
}
