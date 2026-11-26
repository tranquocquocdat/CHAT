import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';

const base = process.env.CHAT_BASE_URL || 'http://127.0.0.1:5173';
async function call(method, path, body) {
  const response = await fetch(base + '/sami/v1' + path, {
    method, headers: { Authorization: 'Bearer demo-alice', 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(25000),
  });
  const data = response.status === 204 ? null : await response.json();
  assert.ok(response.ok, JSON.stringify({ status: response.status, data }));
  return data;
}
const text = (value) => ({ client_msg_id: randomUUID(), type: 'TEXT', text: value, language: 'vi' });
const draft = (result) => result.messages.find(message => message.role === 'SAMI')?.draft;
const ready = (result, amount) => {
  assert.ok(draft(result), JSON.stringify(result));
  assert.equal(draft(result).task_type, 'mobile.topup');
  assert.equal(draft(result).status, 'PENDING_CONFIRM');
  assert.deepEqual(draft(result).missing_fields, []);
  assert.equal(draft(result).amount, amount);
};
for (const mode of ['supplement', 'one-shot', 'image']) {
  const chat = await call('POST', '/chats', {});
  const path = `/chats/${chat.chat_id}/messages`;
  try {
    let result;
    if (mode === 'image') {
      result = await call('POST', path, {
        client_msg_id: randomUUID(), type: 'IMAGE', language: 'vi',
        image: { media_type: 'image/png', data_base64: (await readFile(new URL('../contracts/fixtures/vietqr/topup-details.png', import.meta.url))).toString('base64') },
      });
    } else if (mode === 'one-shot') {
      result = await call('POST', path, text('Nạp 50k cho số 0981234567'));
    } else {
      const first = await call('POST', path, text('Nạp cho số 0981234567'));
      assert.equal(draft(first)?.phone_number, '0981234567');
      assert.equal(draft(first).amount, null);
      const payload = text('50k');
      result = await call('POST', path, payload);
      assert.equal(draft(result).draft_id, draft(first).draft_id);
      assert.ok(draft(result).version > draft(first).version);
      assert.deepEqual(await call('POST', path, payload), result);
    }
    ready(result, 50000);
    assert.equal(draft(result).phone_number, '0981234567');
    const edited = await call('POST', path, {
      client_msg_id: randomUUID(), type: 'ACTION',
      action: { type: 'EDIT_DRAFT', draft_id: draft(result).draft_id, version: draft(result).version, changes: { phone_number: '0912345678', amount: 100000 } },
    });
    ready(edited, 100000);
    assert.equal(draft(edited).phone_number, '0912345678');
    assert.equal(draft(edited).provider_code, 'VINAPHONE');
    assert.ok(draft(edited).version > draft(result).version);
    const history = await call('GET', path + '?limit=2');
    assert.deepEqual(history.items.map(m => m.message_id), edited.messages.map(m => m.message_id));
    assert.equal(history.items[1].draft.amount, 100000);
    console.log(`${mode} topup: review, form edit and history passed`);
  } finally { await call('DELETE', `/chats/${chat.chat_id}`); }
}
