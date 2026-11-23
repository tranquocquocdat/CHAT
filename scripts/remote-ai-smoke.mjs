import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';

// Exercises React's local proxy -> Java/Spring AI -> remote AI. No upstream secrets here.
const base = process.env.CHAT_BASE_URL || 'http://127.0.0.1:5173';
async function call(method, path, body) {
  const response = await fetch(base + '/sami/v1' + path, {
    method,
    headers: { Authorization: 'Bearer demo-alice', 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(25000),
  });
  const data = response.status === 204 ? null : await response.json();
  assert.ok(response.ok, JSON.stringify({ status: response.status, data }));
  if (method === 'POST' && body?.type && body.type !== 'ACTION') {
    const blocks = data.assistant_message?.blocks ?? [];
    assert.ok(
      !blocks.some((block) => ['TB-07', 'TB-12', 'TB-94'].includes(block.tb_code)),
      `Azure AI failed; a QR fallback must not count as remote AI success: ${JSON.stringify(blocks)}`,
    );
  }
  return data;
}
const opened = await call('POST', '/chats', {});
const chats = [opened.chat_id];
const path = `/chats/${opened.chat_id}/messages`;
const text = (value) => ({
  client_msg_id: randomUUID(),
  type: 'TEXT',
  text: value,
  language: 'vi',
});
const draft = (result) =>
  result.assistant_message.blocks.find((block) => block.type === 'transfer_draft')?.draft;
try {
  const first = await call('POST', path, text('Chuyển mẹ tiền chợ'));
  assert.equal(first.phase, 'NEED_INFO', JSON.stringify(first.assistant_message.blocks));
  assert.equal(draft(first)?.target_account, '107870001234');
  assert.equal(draft(first).target_bank.code, '970415');
  assert.equal(draft(first).beneficiary_name, 'NGUYEN THI MAI');
  assert.equal(draft(first).amount, null);
  const payload = text('500k');
  const second = await call('POST', path, payload);
  assert.equal(second.phase, 'ENOUGH_INFO');
  assert.equal(draft(second)?.amount, 500000);
  assert.equal(draft(second).draft_id, draft(first).draft_id);
  assert.ok(draft(second).version > draft(first).version);
  assert.deepEqual(await call('POST', path, payload), second);
  const history = await call('GET', path + '?limit=2');
  assert.equal(history.items.length, 2);
  const image = await call('POST', path, {
    client_msg_id: randomUUID(),
    type: 'IMAGE',
    language: 'vi',
    image: {
      media_type: 'image/png',
      data_base64: (
        await readFile(new URL('../contracts/fixtures/vietqr/vietqr-amount.png', import.meta.url))
      ).toString('base64'),
    },
  });
  assert.equal(image.phase, 'ENOUGH_INFO');
  assert.equal(draft(image)?.amount, 500000);
  assert.equal(draft(image).beneficiary_name, 'NGUYEN VAN CUONG');
  const caption = await call('POST', path, {
    client_msg_id: randomUUID(),
    type: 'IMAGE',
    text: '500k',
    language: 'vi',
    image: {
      media_type: 'image/png',
      data_base64: (
        await readFile(
          new URL('../contracts/fixtures/vietqr/vietqr-no-amount.png', import.meta.url),
        )
      ).toString('base64'),
    },
  });
  assert.equal(caption.phase, 'ENOUGH_INFO');
  assert.equal(draft(caption).amount, 500000);
  assert.ok(!Object.hasOwn(draft(first), 'bank_options'));
  const catalog = await call('GET', '/demo/catalog');
  assert.equal(catalog.banks.filter((bank) => bank.supported).length, 22);
  assert.ok(!catalog.banks.some((bank) => bank.code === '999999' && bank.supported));
  const another = await call('POST', '/chats', {});
  chats.push(another.chat_id);
  const anotherPath = `/chats/${another.chat_id}/messages`;
  const duplicate = await call('POST', anotherPath, text('Chuyển Anh Nam 500k'));
  assert.equal(duplicate.phase, 'NEED_SELECTION');
  const options = duplicate.assistant_message.blocks.find(
    (block) => block.type === 'option_list',
  ).options;
  assert.equal(options.length, 2);
  let current = await call('POST', anotherPath, {
    client_msg_id: randomUUID(),
    type: 'ACTION',
    action: {
      type: 'SELECT_OPTION',
      draft_id: draft(duplicate).draft_id,
      version: draft(duplicate).version,
      option_ref: options[0].ref,
    },
  });
  assert.equal(current.phase, 'ENOUGH_INFO', JSON.stringify(current.assistant_message.blocks));
  assert.equal(draft(current).beneficiary_name, 'LE VAN NAM');
  async function edit(changes) {
    current = await call('POST', anotherPath, {
      client_msg_id: randomUUID(),
      type: 'ACTION',
      action: {
        type: 'EDIT_DRAFT',
        draft_id: draft(current).draft_id,
        version: draft(current).version,
        changes,
      },
    });
    return current;
  }
  await edit({ bank_code: 'TCB', account_no: '19036789012345' });
  assert.equal(current.phase, 'ENOUGH_INFO');
  assert.equal(draft(current).beneficiary_name, 'VU THI LAN');
  assert.ok(!Object.hasOwn(draft(current), 'source_options'));
  await edit({ bank_code: 'CAKE', account_no: 'V0888309634187' });
  assert.equal(current.phase, 'ENOUGH_INFO');
  assert.equal(draft(current).beneficiary_name, 'CHO TOT - 3096341');
  await edit({ bank_code: 'VCB', account_no: '0000000000000' });
  assert.equal(current.phase, 'NEED_INFO');
  assert.equal(draft(current).beneficiary_name, null);
  await edit({ account_no: '0999000003' });
  assert.equal(current.phase, 'CHAT');
  assert.equal(current.assistant_message.active_draft, null);
  console.log(
    JSON.stringify({
      result: 'PASS',
      flow: 'React proxy -> Java Spring AI -> Azure AI',
      same_draft: true,
      mother: 'VietinBank / NGUYEN THI MAI',
      amount: 500000,
      replay: true,
      history_items: history.items.length,
      vietqr: true,
      supported_banks: 22,
      duplicate_selection: true,
      techcombank: true,
      virtual_account: true,
      unknown_lookup: true,
      risk_closed: true,
    }),
  );
} finally {
  for (const id of chats) await call('DELETE', `/chats/${id}`);
}
