import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';
import { createServer } from '../frontend/node_modules/vite/dist/node/index.js';

// Exercises the real remote adapter through an already running development proxy.
// Credentials remain in the proxy configuration, never in this script.
const vite = await createServer({
  root: fileURLToPath(new URL('../frontend', import.meta.url)),
  configFile: false,
  optimizeDeps: { noDiscovery: true, include: [] },
  server: { middlewareMode: true },
  appType: 'custom',
});
let api;
let chatId;
function messages(response) {
  assert.deepEqual(Object.keys(response).sort(), ['chat_id', 'messages']);
  assert.equal(response.messages.length, 2);
  const [user, sami] = response.messages;
  assert.equal(user.role, 'USER');
  assert.equal(sami.role, 'SAMI');
  assert.ok(user.message_id);
  assert.ok(sami.message_id);
  assert.ok(Object.hasOwn(sami, 'draft'));
  for (const message of [user, sami]) {
    assert.equal(Object.hasOwn(message, 'blocks'), false);
    assert.equal(Object.hasOwn(message, 'active_draft'), false);
  }
  return { user, sami };
}
try {
  const { createRemoteApi } = await vite.ssrLoadModule('/src/remote-api.ts');
  api = createRemoteApi(
    (process.env.REMOTE_CHAT_SMOKE_BASE || 'http://127.0.0.1:5173') + '/remote-chat/sami/v1',
  );
  const opened = await api.create();
  chatId = opened.chat_id;
  assert.ok(chatId);
  assert.ok(opened.messages.length);
  const payload = {
    client_msg_id: crypto.randomUUID(),
    type: 'TEXT',
    text: 'Chuyển tiền 6000d',
    language: 'vi',
  };
  const first = messages(await api.post(chatId, payload));
  const draft = first.sami.draft;
  assert.equal(first.user.client_msg_id, payload.client_msg_id);
  assert.equal(draft?.task_type, 'transfer.domestic');
  assert.equal(draft.amount, 6000);
  assert.equal(draft.status, 'PENDING_INPUT');
  const replay = messages(await api.post(chatId, payload));
  assert.equal(replay.sami.message_id, first.sami.message_id);
  assert.equal(replay.sami.draft.version, draft.version);
  const edited = messages(await api.post(chatId, {
    client_msg_id: crypto.randomUUID(),
    type: 'ACTION',
    language: 'vi',
    action: {
      type: 'EDIT_DRAFT',
      draft_id: draft.draft_id,
      version: draft.version,
      changes: { amount: 7000 },
    },
  }));
  assert.equal(edited.sami.draft?.amount, 7000);
  assert.ok(edited.sami.draft.version > draft.version);
  const history = await api.history(chatId, null);
  assert.ok(history.items.some((message) => message.message_id === edited.sami.message_id));
  let imageResult;
  if (process.env.REMOTE_CHAT_SMOKE_IMAGE === '1') {
    const bytes = await readFile(
      new URL('../contracts/fixtures/vietqr/vietqr-amount.png', import.meta.url),
    );
    const image = messages(await api.post(chatId, {
      client_msg_id: crypto.randomUUID(),
      type: 'IMAGE',
      language: 'vi',
      image: { media_type: 'image/png', data_base64: bytes.toString('base64') },
    }));
    imageResult = { status: image.sami.draft?.status, amount: image.sami.draft?.amount };
  }
  console.log(JSON.stringify({
    result: 'PASS',
    text_amount: draft.amount,
    edited_amount: edited.sami.draft.amount,
    replay_same_message: true,
    history_items: history.items.length,
    image: imageResult,
  }));
} catch (error) {
  console.error(JSON.stringify({
    result: 'FAIL', status: error.status, code: error.code, message: error.message,
  }));
  process.exitCode = 1;
} finally {
  // The published remote API has no DELETE; this clears only adapter state.
  if (api && chatId) await api.close(chatId);
  await vite.close();
}
