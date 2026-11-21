import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const base = 'http://127.0.0.1:5173/sami/v1/chats';
const headers = { Authorization: 'Bearer demo-alice', 'Content-Type': 'application/json' };
async function call(method, path, body) {
  const r = await fetch(base + path, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(25000),
  });
  const data = r.status === 204 ? null : await r.json();
  assert.ok(r.ok, JSON.stringify(data));
  return data;
}
const opened = await call('POST', '', {}),
  path = '/' + opened.chat_id;
const draft = (r) => r.assistant_message.blocks.find((b) => b.type === 'transfer_draft')?.draft;
const payload = (text) => ({
  type: 'TEXT',
  text,
  language: 'vi',
  client_msg_id: crypto.randomUUID(),
});
let current;
async function say(text) {
  current = await call('POST', path + '/messages', payload(text));
  return current;
}
async function edit(changes) {
  const d = draft(current);
  current = await call('POST', path + '/messages', {
    type: 'ACTION',
    client_msg_id: crypto.randomUUID(),
    action: { type: 'EDIT_DRAFT', draft_id: d.draft_id, version: d.version, changes },
  });
}
try {
  current = await call('POST', path + '/messages', {
    type: 'IMAGE',
    client_msg_id: crypto.randomUUID(),
    image: {
      media_type: 'image/png',
      data_base64: (
        await readFile(new URL('../contracts/fixtures/vietqr/vietqr-amount.png', import.meta.url))
      ).toString('base64'),
    },
  });
  const id = draft(current).draft_id;
  const reject = payload('Sai số tiền 500k');
  current = await call('POST', path + '/messages', reject);
  assert.equal(current.phase, 'NEED_INFO', JSON.stringify(current.assistant_message.blocks));
  assert.equal(draft(current).amount, null);
  assert.equal(draft(current).draft_id, id);
  assert.deepEqual(await call('POST', path + '/messages', reject), current);
  await say('Sửa số tiền thành 600k');
  assert.equal(draft(current).amount, 600000);
  await say('Sai ngân hàng VCB');
  assert.equal(draft(current).target_bank, null);
  assert.equal(draft(current).beneficiary_name, null);
  await edit({ bank_code: 'VCB' });
  assert.equal(current.phase, 'ENOUGH_INFO');
  await say('Sai rồi');
  assert.equal(current.phase, 'NEED_INFO');
  assert.equal(draft(current).status, 'PENDING_INPUT');
  await edit({ amount: 700000 });
  assert.equal(current.phase, 'ENOUGH_INFO');
  await say('Sai người nhận rồi');
  assert.equal(draft(current).target_bank, null);
  assert.equal(draft(current).target_account, null);
  assert.equal(draft(current).beneficiary_name, null);
  console.log(
    JSON.stringify({
      result: 'PASS',
      same_draft: true,
      replay: true,
      amount_reasked: true,
      replacement: true,
      bank_reasked: true,
      vague_clarification: true,
      form_recovery: true,
      recipient_reasked: true,
    }),
  );
} finally {
  await call('DELETE', path);
}
