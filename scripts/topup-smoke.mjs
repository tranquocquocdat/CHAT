import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

const base = process.env.CHAT_BASE_URL || 'http://127.0.0.1:5173';
async function call(method, path, body, owner = 'demo-alice') {
  const response = await fetch(base + '/sami/v1' + path, {
    method,
    headers: { Authorization: `Bearer ${owner}`, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(25000),
  });
  const data = response.status === 204 ? null : await response.json();
  assert.ok(response.ok, JSON.stringify({ status: response.status, data }));
  assert.ok(
    !data?.assistant_message?.blocks?.some((b) =>
      ['TB-94', 'TB-12', 'PROCESSING_ERROR'].includes(b.code || b.tb_code),
    ),
    'Upstream failed',
  );
  return data;
}
const text = (value) => ({
  client_msg_id: randomUUID(),
  type: 'TEXT',
  text: value,
  language: 'vi',
});
const draft = (r) => r.assistant_message.blocks.find((b) => b.type === 'topup_draft')?.draft;
for (const owner of ['demo-alice', 'demo-bob']) {
  const chat = await call('POST', '/chats', {}, owner);
  const path = `/chats/${chat.chat_id}/messages`;
  try {
    const first = await call('POST', path, text('Nạp cho số 0981234567'), owner);
    assert.equal(first.phase, 'NEED_INFO');
    assert.equal(draft(first).phone_number, '0981234567');
    const payload = text('50k');
    const second = await call('POST', path, payload, owner);
    assert.equal(second.phase, owner === 'demo-bob' ? 'NEED_EDIT' : 'ENOUGH_INFO');
    assert.equal(draft(second).amount, 50000);
    assert.equal(draft(second).draft_id, draft(first).draft_id);
    assert.ok(draft(second).version > draft(first).version);
    assert.deepEqual(await call('POST', path, payload, owner), second);
    if (owner === 'demo-alice') {
      const corrected = await call('POST', path, text('Đổi số điện thoại thành 0912345678'), owner);
      assert.equal(draft(corrected).phone_number, '0912345678');
      assert.equal(draft(corrected).provider_code, 'VINAPHONE');
      const unsupported = await call('POST', path, text('Đổi mệnh giá thành 70k'), owner);
      assert.equal(draft(unsupported).amount, null);
      assert.equal(unsupported.phase, 'NEED_INFO');
      const history = await call('GET', path + '?limit=2', undefined, owner);
      assert.equal(history.items.length, 2);
      const cancelled = await call('POST', path, text('Hủy nạp tiền'), owner);
      assert.equal(cancelled.assistant_message.active_draft, null);
    }
    console.log(`${owner}: topup fill, validation, replay and history passed`);
  } finally {
    await call('DELETE', `/chats/${chat.chat_id}`, undefined, owner);
  }
}
