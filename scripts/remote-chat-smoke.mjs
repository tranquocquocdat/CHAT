import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import { createServer } from '../frontend/node_modules/vite/dist/node/index.js';
import { readFile } from 'node:fs/promises';

// Runs the actual React API adapter through the development proxy. No credentials in this script.
const vite = await createServer({
  root: fileURLToPath(new URL('../frontend', import.meta.url)),
  configFile: false,
  optimizeDeps: { noDiscovery: true, include: [] },
  server: { middlewareMode: true },
  appType: 'custom',
});
try {
  const { createRemoteApi } = await vite.ssrLoadModule('/src/remote-api.ts');
  const api = createRemoteApi(
    (process.env.REMOTE_CHAT_SMOKE_BASE || 'http://127.0.0.1:5173') + '/remote-chat/sami/v1',
  );
  const opened = await api.create();
  assert.ok(opened.chat_id);
  assert.ok(opened.messages.length);
  const quickPayload = {
    client_msg_id: crypto.randomUUID(),
    type: 'QUICK_REPLY',
    quick_reply_id: 'qr:transfer_text',
    text: 'Chuyển tiền bằng tin nhắn',
    language: 'vi',
  };
  assert.ok(opened.messages.some((m) => m.blocks?.some((b) => b.type === 'quick_replies')));
  const quick = await api.post(opened.chat_id, quickPayload);
  assert.ok(quick.assistant_message.message_id);
  assert.equal(quick.user_message.text, 'Chuyển tiền bằng tin nhắn');
  const quickReplay = await api.post(opened.chat_id, quickPayload);
  assert.equal(quickReplay.assistant_message.message_id, quick.assistant_message.message_id);
  const payload = {
    client_msg_id: crypto.randomUUID(),
    type: 'TEXT',
    text: '6000d',
    language: 'vi',
  };
  const first = await api.post(opened.chat_id, payload);
  const draft = first.assistant_message.blocks.find((b) => b.type === 'transfer_draft')?.draft;
  assert.equal(draft?.amount, 6000);
  assert.equal(first.phase, 'NEED_INFO');
  const replay = await api.post(opened.chat_id, payload);
  assert.equal(replay.assistant_message.message_id, first.assistant_message.message_id);
  assert.equal(
    replay.assistant_message.active_draft.version,
    first.assistant_message.active_draft.version,
  );
  const edited = await api.post(opened.chat_id, {
    client_msg_id: crypto.randomUUID(),
    type: 'ACTION',
    language: 'vi',
    action: {
      type: 'EDIT_DRAFT',
      draft_id: draft.draft_id,
      version: draft.version,
      changes: { amount: 7000 },
    },
  });
  const changed = edited.assistant_message.blocks.find((b) => b.type === 'transfer_draft')?.draft;
  assert.equal(changed?.amount, 7000);
  assert.ok(changed.version > draft.version);
  const history = await api.history(opened.chat_id, null);
  assert.ok(history.items.length);
  assert.ok(history.items.some((m) => m.message_id === edited.assistant_message.message_id));
  let imageResult;
  if (process.env.REMOTE_CHAT_SMOKE_IMAGE === '1') {
    const bytes = await readFile(
      new URL('../contracts/fixtures/vietqr/vietqr-amount.png', import.meta.url),
    );
    const image = await api.post(opened.chat_id, {
      client_msg_id: crypto.randomUUID(),
      type: 'IMAGE',
      language: 'vi',
      image: { media_type: 'image/png', data_base64: bytes.toString('base64') },
    });
    imageResult = {
      phase: image.phase,
      amount: image.assistant_message.blocks.find((b) => b.type === 'transfer_draft')?.draft.amount,
    };
    assert.ok(image.assistant_message.message_id);
  }
  console.log(
    JSON.stringify({
      result: 'PASS',
      chat_id: opened.chat_id,
      quick_reply: true,
      text_amount: draft.amount,
      edited_amount: changed.amount,
      phase: edited.phase,
      replay_same_message: true,
      history_items: history.items.length,
      image: imageResult,
    }),
  );
  await api.close(opened.chat_id); // Published remote API has no DELETE; local cleanup only.
} catch (error) {
  console.error(
    JSON.stringify({
      result: 'FAIL',
      status: error.status,
      code: error.code,
      message: error.message,
    }),
  );
  process.exitCode = 1;
} finally {
  await vite.close();
}
