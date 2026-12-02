import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { createBankingMock } from '../server.mjs';

let server, base;
before(async () => {
  server = await createBankingMock({ key: 'test-key' });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => server?.close());
async function call(path, body) {
  return fetch(base + '/mock/banking/v1' + path, {
    method: body ? 'POST' : 'GET',
    headers: { 'X-Internal-Key': 'test-key', 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  });
}
test('requires internal auth', async () => {
  assert.equal(
    (await fetch(base + '/mock/banking/v1/accounts?customer_id=demo-alice')).status,
    401,
  );
});
test('account mock returns source IDs and usable balances', async () => {
  const body = await (await call('/accounts?customer_id=demo-alice')).json();
  assert.equal(body.data.length, 2);
  assert.equal(body.data[0].ref, 'source-demo');
  assert.equal(body.data[0].available_balance, 20000000);
  assert.equal(typeof body.data[0].account_no, 'string');
});
test('supports saved, empty and duplicate beneficiary profiles', async () => {
  for (const [owner, motherCount] of [
    ['demo-alice', 1],
    ['demo-empty', 0],
    ['demo-duplicate', 2],
  ]) {
    const body = await (await call('/beneficiaries?customer_id=' + owner)).json();
    assert.equal(body.data.filter((item) => item.display_name === 'Mẹ').length, motherCount);
    if (owner === 'demo-empty') assert.equal(body.data.length, 0);
  }
});
test('directory distinguishes supported banks', async () => {
  const body = await (await call('/banks')).json();
  assert.equal(body.data.length, 23);
  assert.equal(body.data.filter((bank) => bank.supported).length, 22);
  assert.equal(body.data.find((bank) => bank.provider_code === 'VCB').code, '970436');
});

test('two saved recipients named Cuong can be selected and officially verified', async () => {
  const { data } = await (await call('/beneficiaries?customer_id=demo-alice')).json();
  const choices = data.filter(item => item.display_name === 'Cường');
  assert.equal(choices.length, 2);
  assert.equal(new Set(choices.map(item => `${item.bank_code}:${item.account_no}`)).size, 2);
  for (const item of choices) {
    const response = await call('/name-inquiry', { bank_code: item.bank_code, account_no: item.account_no });
    assert.equal(response.status, 200);
    assert.equal((await response.json()).data.name, item.name);
  }
});
test('inquiry uses the bank/account pair and keeps leading zeros', async () => {
  const response = await call('/name-inquiry', { bank_code: '970436', account_no: '0123456789' });
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.data.name, 'NGUYEN VAN CUONG');
  assert.equal(body.data.account_no, '0123456789');
  assert.equal(
    (await call('/name-inquiry', { bank_code: '970407', account_no: '0123456789' })).status,
    404,
  );
});
test('rejects numeric account identifiers and unknown customers', async () => {
  assert.equal(
    (await call('/name-inquiry', { bank_code: 'VCB', account_no: 123456789 })).status,
    400,
  );
  assert.equal((await call('/accounts?customer_id=someone-else')).status, 400);
});

test('serves centralized topup settings and service-specific daily limits', async () => {
  const settings = await fetch(
    base +
      '/setting/data-items?groupCode=FEATURE_SETTING&parentGroupCode=GENERAL&dataKey=TOPUP_SETTING',
    { headers: { 'X-Internal-Key': 'test-key' } },
  );
  assert.equal(settings.status, 200);
  const record = (await settings.json()).data[0];
  assert.equal(record.status, 'ACTIVE');
  assert.ok(record.additionalData.TOPUP_PHONE_PACKAGE.split('|').includes('100000'));
  const normal = await call('/limits?customer_id=demo-alice&service=mobile.topup');
  assert.equal(normal.status, 200);
  assert.equal((await normal.json()).data.daily_limit, 1000000);
  const limited = (await (await call('/limits?customer_id=demo-bob&service=mobile.topup')).json())
    .data;
  assert.equal(limited.daily_limit - limited.daily_used, 20000);
});
