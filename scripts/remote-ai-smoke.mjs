import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';

// Local UI proxy -> Java Chat -> Azure AI. No AI credential enters this script.
const base = process.env.CHAT_BASE_URL || 'http://127.0.0.1:5173';
async function call(method, path, body, expected = method === 'DELETE' ? 204 : 200, owner = 'demo-alice') {
  const response = await fetch(base + '/sami/v1' + path, {
    method, headers: { Authorization: `Bearer ${owner}`, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(25000),
  });
  const result = response.status === 204 ? null : await response.json();
  assert.equal(response.status, expected, JSON.stringify(result));
  if (method === 'POST' && path.endsWith('/messages') && expected === 200) {
    assert.deepEqual(Object.keys(result).sort(), ['chatId', 'messages']);
    assert.deepEqual(result.messages.map(m => m.role), ['USER', 'SAMI']);
    for (const message of result.messages) {
      assert.equal(Object.hasOwn(message, 'blocks'), false);
      assert.equal(Object.hasOwn(message, 'active_draft'), false);
    }
    assert.ok(Object.hasOwn(result.messages[1], 'draft'));
  }
  return result;
}
const text = (value) => ({ clientMessageId: randomUUID(), type: 'TEXT', text: value, language: 'vi' });
const draft = (result) => result.messages.find(message => message.role === 'SAMI')?.draft;
const ready = (result, amount) => {
  assert.ok(draft(result), JSON.stringify(result));
  assert.equal(draft(result).taskType, 'transfer.domestic');
  assert.equal(draft(result).status, 'PENDING_CONFIRM');
  assert.deepEqual(draft(result).missingFields, []);
  assert.equal(draft(result).amount, amount);
};
async function session(run) {
  const chat = await call('POST', '/chats', {}, 201);
  assert.deepEqual(Object.keys(chat).sort(), ['chatId', 'config', 'messages']);
  assert.equal(chat.messages[0].draft, null);
  try { await run(`/chats/${chat.chatId}/messages`); }
  finally { await call('DELETE', `/chats/${chat.chatId}`); }
}
await session(async path => {
  const first = await call('POST', path, text('Chuyển mẹ tiền chợ'));
  assert.equal(draft(first)?.targetAccount, '107870001234');
  assert.equal(draft(first).beneficiaryName, 'NGUYEN THI MAI');
  assert.equal(draft(first).amount, null);
  const payload = text('500k');
  const second = await call('POST', path, payload);
  ready(second, 500000);
  assert.equal(draft(second).draftId, draft(first).draftId);
  assert.ok(draft(second).version > draft(first).version);
  assert.deepEqual(await call('POST', path, payload), second);
  const edit = {
    requestId: randomUUID(), version: draft(second).version, changes: { amount: 600000 },
  };
  const edited = await call('PATCH', path.replace('/messages', `/drafts/${draft(second).draftId}`), edit);
  ready(edited, 600000);
  assert.ok(draft(edited).version > draft(second).version);
  const history = await call('GET', path + '?limit=2');
  assert.equal(history.items.at(-1).messageId, edited.messages[0].messageId);
  assert.equal(history.hasMore, true);
  const older = await call('GET', path + '?limit=2&before=' + encodeURIComponent(history.nextCursor));
  const a = older.items.at(-1), b = history.items[0];
  assert.ok(Date.parse(a.createdAt) < Date.parse(b.createdAt) || (Date.parse(a.createdAt) === Date.parse(b.createdAt) && a.messageId < b.messageId));
  assert.deepEqual(older.items.map(m => m.messageId), second.messages.map(m => m.messageId));
  const conflict = await call('POST', path, { ...payload, text: '600k' }, 409);
  assert.equal(conflict.code, 'IDEMPOTENCY_CONFLICT');
  const stale = await call('POST', path, { ...edit, clientMessageId: randomUUID() }, 409);
  assert.equal(stale.code, 'STALE_DRAFT');
  await call('GET', path + '?limit=2', undefined, 404, 'demo-bob');
});
for (const [fixture, amount] of [
  ['vietqr/vietqr-amount.png', 500000],
  ['vietqr/vietqr-no-amount.png', null],
  ['images/transfer-details.png', 500000],
]) {
  await session(async path => {
    const input = {
      clientMessageId: randomUUID(), type: 'IMAGE', language: 'vi',
      image: { mediaType: 'image/png', dataBase64: (await readFile(new URL('../contracts/fixtures/' + fixture, import.meta.url))).toString('base64') },
    };
    const response = await call('POST', path, input);
    assert.equal(draft(response)?.targetAccount, '0123456789', JSON.stringify(response));
    assert.equal(draft(response).beneficiaryName, 'NGUYEN VAN CUONG');
    assert.equal(draft(response).amount, amount);
    if (amount === null) {
      const filled = await call('POST', path, text('500k'));
      ready(filled, 500000);
      assert.equal(draft(filled).draftId, draft(response).draftId);
    } else ready(response, amount);
  });
}
console.log(JSON.stringify({ result: 'PASS', flow: 'Local Chat -> Azure AI', transfer: true, same_draft: true, replay: true, form_edit: true, cursor_history: true, azure_qr_images: 2, printed_image: true, basic_negative: true }));
