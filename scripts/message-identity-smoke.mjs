import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

const base = process.env.CHAT_BASE_URL || 'http://127.0.0.1:8080';
const headers = { Authorization: 'Bearer demo-alice', 'Content-Type': 'application/json', 'X-LanguageCode': 'vi' };
const chats = [];
async function call(path, method = 'GET', body, expected = 200) {
  const response = await fetch(base + '/sami/v1' + path, { method, headers,
    ...(body ? { body: JSON.stringify(body) } : {}) });
  assert.equal(response.status, expected, `${method} ${path}`);
  return expected === 204 ? null : response.json();
}
try {
  const payload = { clientMessageId: randomUUID(), type: 'TEXT', text: 'Chuyển mẹ tiền chợ' };
  for (let i = 0; i < 2; i++) {
    const opened = await call('/chats', 'POST', undefined, 201);
    chats.push(opened.chatId);
    const path = `/chats/${opened.chatId}/messages`;
    const sent = await call(path, 'POST', payload);
    assert.equal(sent.messages[0].messageId, payload.clientMessageId);
    assert.equal(sent.messages[0].role, 'USER');
    assert.ok(sent.messages.every(message => !('clientMessageId' in message)));
    assert.notEqual(sent.messages[1].messageId, payload.clientMessageId);
    assert.deepEqual(await call(path, 'POST', payload), sent);
    await call(path, 'POST', { ...payload, text: 'Khác nội dung' }, 409);
    await call(path, 'POST', { ...payload, clientMessageId: 'not-a-uuid' }, 400);
    const history = await call(path + '?limit=2');
    assert.deepEqual(history.items, sent.messages);
    assert.equal(history.hasMore, true);
    const older = await call(path + '?limit=2&before=' + encodeURIComponent(history.nextCursor));
    assert.equal(older.items.length, 1);
    assert.equal(older.items[0].messageId, opened.messages[0].messageId);
  }
  console.log('PASS: client UUID = USER messageId, no duplicate response field, identical replay/history, ID conflict, invalid UUID, cursor and cross-chat reuse.');
} finally {
  for (const chat of chats) await call(`/chats/${chat}`, 'DELETE', undefined, 204);
}
