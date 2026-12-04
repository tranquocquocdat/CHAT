import assert from 'node:assert/strict';
import { mkdir, writeFile } from 'node:fs/promises';

// Only public demo data is captured. The freshly issued bearer never leaves memory.
const base = 'https://sacompay-mock.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io';
async function get(path, options = {}) {
  const response = await fetch(base + path, { ...options, signal: AbortSignal.timeout(25000) });
  assert.ok(response.ok, `Mock ${path.split('?')[0]} returned HTTP ${response.status}`);
  return response.json();
}
const login = await get('/mock/identity/v1/token', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ customer_id: 'demo-001' }),
});
assert.ok(
  typeof login.access_token === 'string' && login.access_token.length > 0,
  'Mock token is missing',
);
const headers = {
  Authorization: `Bearer ${login.access_token}`,
  'x-deviceid': '1eb22d6a-6c4e-4d8e-9b7f-2a1d4e4b209a',
};
const files = await Promise.all([
  get('/banks?pageSize=200', { headers }),
  get('/beneficiaries?isSaved=true&pageSize=100&pageNumber=1', { headers }),
  get('/mock/name-inquiry/v1/accounts'),
]);
for (const data of files) {
  assert.ok(Array.isArray(data.data) && data.data.length > 0, 'Empty mock dataset');
  if (data.pagination)
    assert.equal(
      data.data.length,
      data.pagination.totalRecords,
      'Mock snapshot is incomplete; fetch remaining pages before replacing fixtures',
    );
}
const directory = new URL('../sacompay-chat-service/src/test/resources/fixtures/sacompay/', import.meta.url);
await mkdir(directory, { recursive: true });
for (const [index, name] of ['banks', 'beneficiaries', 'name-inquiry'].entries())
  await writeFile(new URL(name + '.json', directory), JSON.stringify(files[index], null, 2) + '\n');
console.log(
  JSON.stringify({
    result: 'PASS',
    banks: files[0].data.length,
    beneficiaries: files[1].data.length,
    lookup_accounts: files[2].data.length,
  }),
);
