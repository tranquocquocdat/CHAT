import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { randomUUID } from 'node:crypto';

const require = createRequire(new URL('../ai-mock/package.json', import.meta.url));
const Ajv2020 = require('ajv/dist/2020').default;
const contract = JSON.parse(
  await readFile(new URL('../contracts/chat-service.openapi.json', import.meta.url), 'utf8'),
);
const ajv = new Ajv2020({ strict: false, validateFormats: false });
ajv.addSchema(contract, 'chat');
const turnValidator = ajv.compile({ $ref: 'chat#/components/schemas/TurnResponse' });
const base = process.env.CHAT_BASE_URL ?? 'http://127.0.0.1:8080';
const token = process.env.DEMO_TOKEN ?? 'demo-alice';
const opened = [];
const log = (message) => console.log(`PASS ${message}`);
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const call = async (method, path, body, owner = token) => {
  const response = await fetch(base + path, {
    method,
    headers: {
      Authorization: `Bearer ${owner}`,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(25000),
  });
  const text = await response.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { status: response.status, data };
};
const open = async (owner = token) => {
  const result = await call('POST', '/sami/v1/chats', null, owner);
  assert.equal(result.status, 201, JSON.stringify(result));
  assert.ok(result.data.chat_id);
  opened.push({ id: result.data.chat_id, owner });
  return result.data.chat_id;
};
const post = async (id, body, owner = token) => {
  const result = await call('POST', `/sami/v1/chats/${id}/messages`, body, owner);
  assert.equal(result.status, 200, JSON.stringify(result));
  assert.ok(turnValidator(result.data), JSON.stringify(turnValidator.errors));
  return result.data;
};
const text = (message) => ({
  client_msg_id: randomUUID(),
  type: 'TEXT',
  text: message,
  language: 'vi',
});
const draft = (response) =>
  response.assistant_message.blocks.find((block) => block.type === 'transfer_draft')?.draft;
const image = async (name, caption) => ({
  client_msg_id: randomUUID(),
  type: 'IMAGE',
  ...(caption ? { text: caption } : {}),
  image: {
    media_type: 'image/png',
    data_base64: (
      await readFile(new URL(`../contracts/fixtures/vietqr/${name}.png`, import.meta.url))
    ).toString('base64'),
  },
});

let ready = false;
for (let attempt = 0; attempt < 120; attempt++) {
  try {
    const result = await call('POST', '/sami/v1/chats');
    if (result.status === 201) {
      opened.push({ id: result.data.chat_id, owner: token });
      ready = true;
      break;
    }
  } catch {}
  await pause(1000);
}
assert.ok(ready, `Chat did not become ready at ${base}`);
try {
  const id = await open();
  const first = await post(id, text('Chuyển mẹ tiền chợ'));
  assert.equal(draft(first).target_account, '0123456789');
  assert.equal(draft(first).amount, null);
  assert.equal(first.phase, 'NEED_INFO');
  assert.ok(first.assistant_message.blocks.some((block) => block.tb_code === 'DEMO-ASK-AMOUNT'));
  const suggestions = first.assistant_message.blocks.find(
    (block) => block.type === 'amount_suggestions',
  );
  assert.equal(suggestions.version, draft(first).version);
  const fill = text('500k');
  const second = await post(id, fill);
  assert.equal(draft(second).draft_id, draft(first).draft_id);
  assert.equal(draft(second).amount, 500000);
  assert.ok(draft(second).version > draft(first).version);
  assert.equal(second.phase, 'ENOUGH_INFO');
  assert.equal(draft(second).status, 'PENDING_CONFIRM');
  assert.ok(!Object.hasOwn(draft(second), 'action_button'));
  assert.ok(second.assistant_message.blocks.some((block) => block.tb_code === 'TB-03'));
  assert.ok(!second.assistant_message.blocks.some((block) => block.tb_code === 'TB-30'));
  log('two-turn transfer uses one draft, verified amount and official lookup');
  assert.deepEqual(await post(id, fill), second);
  const mismatch = await call('POST', `/sami/v1/chats/${id}/messages`, { ...fill, text: '600k' });
  assert.equal(mismatch.status, 409);
  assert.equal(mismatch.data.code, 'IDEMPOTENCY_CONFLICT');
  log('lost-response replay is byte-equivalent in meaning; changed payload conflicts');
  for (const method of ['GET', 'POST', 'DELETE']) {
    const path = `/sami/v1/chats/${id}${method === 'DELETE' ? '' : '/messages'}`;
    const result = await call(method, path, method === 'POST' ? text('500k') : null, 'demo-bob');
    assert.equal(result.status, 404, `${method} owner isolation: ${JSON.stringify(result)}`);
  }
  assert.equal((await call('GET', `/sami/v1/chats/${id}/messages`, null, 'bad-token')).status, 401);
  log('owner isolation on history, send, close and invalid token');
  const page1 = await call('GET', `/sami/v1/chats/${id}/messages?limit=2`);
  assert.equal(page1.status, 200);
  assert.equal(page1.data.items.length, 2);
  assert.equal(page1.data.has_more, true);
  const seen = new Set(page1.data.items.map((item) => item.message_id));
  await post(id, text('cảm ơn'));
  let cursor = page1.data.next_cursor,
    previous = page1.data.items[0].sequence,
    pages = 1;
  while (cursor) {
    const page = await call(
      'GET',
      `/sami/v1/chats/${id}/messages?limit=2&before=${encodeURIComponent(cursor)}`,
    );
    assert.equal(page.status, 200);
    assert.ok(page.data.items.every((item) => item.sequence < previous));
    for (const item of page.data.items) {
      assert.ok(!seen.has(item.message_id));
      seen.add(item.message_id);
    }
    previous = page.data.items[0].sequence;
    cursor = page.data.next_cursor;
    pages++;
    if (!cursor) {
      assert.equal(page.data.has_more, false);
      assert.equal(page.data.next_cursor, null);
    }
  }
  assert.ok(pages >= 3);
  assert.equal(seen.size, 5);
  assert.equal((await call('GET', `/sami/v1/chats/${id}/messages?before=invalid`)).status, 400);
  const other = await open();
  assert.equal(
    (
      await call(
        'GET',
        `/sami/v1/chats/${other}/messages?before=${encodeURIComponent(page1.data.next_cursor)}`,
      )
    ).status,
    400,
  );
  log('keyset history is stable across an intervening insert; invalid/cross-chat cursors rejected');

  const empty = await open('demo-empty');
  const missing = await post(empty, text('Chuyển mẹ tiền chợ'), 'demo-empty');
  assert.equal(draft(missing).target_bank, null);
  assert.equal(missing.phase, 'NEED_INFO');
  assert.ok(
    missing.assistant_message.blocks.some((block) => block.tb_code === 'DEMO-CONTACT-NOT-FOUND'),
  );
  assert.ok(missing.assistant_message.blocks.some((block) => block.tb_code === 'TB-08'));
  const newRecipient = await post(empty, text('Vietcombank STK 0123456789 500k'), 'demo-empty');
  assert.equal(draft(newRecipient).amount, 500000);
  assert.equal(newRecipient.phase, 'ENOUGH_INFO');
  assert.ok(!Object.hasOwn(draft(newRecipient), 'is_new_recipient'));
  assert.ok(
    newRecipient.assistant_message.blocks.some(
      (block) => block.tb_code === 'TB-NEW-ACC-1' && block.level === 'warning',
    ),
  );
  const sequential = await open('demo-empty');
  await post(sequential, text('Chuyển mẹ tiền chợ'), 'demo-empty');
  await post(sequential, text('Vietcombank'), 'demo-empty');
  const accountOnly = await post(sequential, text('0123456789'), 'demo-empty');
  assert.equal(draft(accountOnly).target_account, '0123456789');
  assert.equal(draft(accountOnly).amount, null);
  assert.equal(accountOnly.phase, 'NEED_INFO');
  assert.equal((await post(sequential, text('500k'), 'demo-empty')).phase, 'ENOUGH_INFO');
  const unknownAccount = await open('demo-empty');
  const lookupFailure = await post(
    unknownAccount,
    text('Chuyển Vietcombank STK 0999999999 500k'),
    'demo-empty',
  );
  assert.equal(draft(lookupFailure).beneficiary_name, null);
  assert.equal(lookupFailure.phase, 'NEED_INFO');
  assert.ok(draft(lookupFailure).missing_fields.includes('beneficiary_name'));
  assert.ok(
    lookupFailure.assistant_message.blocks.some(
      (block) => block.tb_code === 'DEMO-LOOKUP-NOT-FOUND',
    ),
  );
  const duplicate = await open('demo-duplicate');
  const choices = await post(duplicate, text('Chuyển mẹ tiền chợ'), 'demo-duplicate');
  const options = choices.assistant_message.blocks.find((block) => block.type === 'option_list');
  assert.equal(options.options.length, 2);
  const action = {
    client_msg_id: randomUUID(),
    type: 'ACTION',
    action: {
      draft_id: options.draft_id,
      version: options.version,
      option_ref: options.options[0].ref,
    },
  };
  const selected = await post(duplicate, action, 'demo-duplicate');
  assert.ok(draft(selected).beneficiary_name);
  const stale = await call(
    'POST',
    `/sami/v1/chats/${duplicate}/messages`,
    { ...action, client_msg_id: randomUUID() },
    'demo-duplicate',
  );
  assert.equal(stale.status, 409);
  log(
    'empty contacts accept a new destination; duplicate contacts require a scoped versioned option',
  );
  const typedChoice = await open('demo-duplicate');
  await post(typedChoice, text('Chuyển mẹ tiền chợ'), 'demo-duplicate');
  const explicitChoice = await post(typedChoice, text('VCB STK 0123456789 500k'), 'demo-duplicate');
  assert.equal(explicitChoice.phase, 'ENOUGH_INFO');
  assert.ok(!explicitChoice.assistant_message.blocks.some((block) => block.type === 'option_list'));
  log(
    'typed destination resolves an obsolete alias choice; account-only input never supplies amount',
  );
  const correctionChat = await open();
  await post(correctionChat, text('Chuyển mẹ tiền chợ'));
  const corrected = await post(correctionChat, text('đổi mẹ sang MB STK 0000123456 500k'));
  assert.equal(draft(corrected).target_bank.code, '970422');
  assert.equal(draft(corrected).target_account, '0000123456');
  assert.equal(draft(corrected).beneficiary_name, 'TRAN THI MAI');
  assert.equal(corrected.phase, 'ENOUGH_INFO');
  const ambiguous = await post(correctionChat, text('500k hoặc 600k'));
  assert.equal(draft(ambiguous).amount, null);
  assert.equal(ambiguous.phase, 'NEED_SELECTION');
  const amountOptions = ambiguous.assistant_message.blocks.find(
    (block) => block.type === 'option_list',
  );
  assert.equal(amountOptions.field, 'amount');
  const selectedAmount = await post(correctionChat, {
    client_msg_id: randomUUID(),
    type: 'ACTION',
    action: {
      draft_id: amountOptions.draft_id,
      version: amountOptions.version,
      option_ref: amountOptions.options[1].ref,
    },
  });
  assert.equal(draft(selectedAmount).amount, 600000);
  assert.equal(selectedAmount.phase, 'ENOUGH_INFO');
  log(
    'verified recipient correction takes precedence over alias; differing amounts invalidate ready draft',
  );

  const busyChat = await open();
  const busyPayload = text('mock:timeout');
  const firstBusy = call('POST', `/sami/v1/chats/${busyChat}/messages`, busyPayload);
  let observedPending = false;
  for (let attempt = 0; attempt < 50; attempt++) {
    const page = await call('GET', `/sami/v1/chats/${busyChat}/messages`);
    if (page.data.items.some((item) => item.client_msg_id === busyPayload.client_msg_id)) {
      observedPending = true;
      break;
    }
    await pause(10);
  }
  assert.ok(observedPending);
  const during = await call('POST', `/sami/v1/chats/${busyChat}/messages`, busyPayload);
  assert.equal(during.status, 409);
  assert.equal(during.data.code, 'TURN_IN_PROGRESS');
  assert.equal(during.data.retryable, true);
  const busyComplete = await firstBusy;
  assert.equal(busyComplete.status, 200);
  assert.deepEqual(await post(busyChat, busyPayload), busyComplete.data);
  log(
    'concurrent retry conflicts while processing; technical error result is persisted for replay',
  );

  const qrChat = await open();
  const complete = await post(qrChat, await image('vietqr-amount'));
  assert.equal(complete.phase, 'ENOUGH_INFO');
  assert.equal(draft(complete).amount, 500000);
  assert.ok(complete.assistant_message.blocks.some((block) => block.tb_code === 'TB-02'));
  assert.ok(!Object.hasOwn(draft(complete), 'sources'));
  const noAmount = await open();
  const qrFirst = await post(noAmount, await image('vietqr-no-amount'));
  assert.equal(draft(qrFirst).amount, null);
  const qrSecond = await post(noAmount, text('500k'));
  assert.equal(draft(qrFirst).draft_id, draft(qrSecond).draft_id);
  assert.equal(qrSecond.phase, 'ENOUGH_INFO');
  const captionChat = await open();
  assert.equal(
    (await post(captionChat, await image('vietqr-no-amount', '500k'))).phase,
    'ENOUGH_INFO',
  );
  const conflictChat = await open();
  assert.notEqual(
    (await post(conflictChat, await image('vietqr-amount', '600k'))).phase,
    'ENOUGH_INFO',
  );
  const fallbackChat = await open();
  assert.equal(
    (await post(fallbackChat, await image('vietqr-amount', 'mock:http-error'))).phase,
    'ENOUGH_INFO',
  );
  const timeoutChat = await open();
  assert.equal(
    (await post(timeoutChat, await image('vietqr-amount', 'mock:timeout'))).phase,
    'ENOUGH_INFO',
  );
  const ordinary = await open();
  const ordinaryResult = await post(ordinary, await image('unrelated-qr'));
  assert.notEqual(ordinaryResult.phase, 'ENOUGH_INFO');
  const invalid = await open();
  const invalidResult = await post(invalid, await image('vietqr-invalid-crc'));
  assert.notEqual(invalidResult.phase, 'ENOUGH_INFO');
  log(
    'actual PNG QR: amount, no amount, caption, follow-up, conflicts, HTTP/timeout fallback and rejection',
  );

  for (const [phrase, amount] of [
    ['500k', 500000],
    ['Chuyển mẹ 1tr2 tiền chợ', 1200000],
    ['Chuyển mẹ 12tr5', 12500000],
    ['Chuyển mẹ 2 củ', 2000000],
  ]) {
    const chat = await open();
    const response = await post(chat, text(phrase));
    assert.equal(draft(response).amount, amount, phrase);
    assert.equal(response.assistant_message.active_draft.draft_id, draft(response).draft_id);
    assert.ok(!Object.hasOwn(response, 'active_draft'));
  }
  const editable = await open();
  const initial = await post(editable, text('Chuyển mẹ tiền chợ'));
  const editPayload = (response, changes) => ({
    client_msg_id: randomUUID(),
    type: 'ACTION',
    action: {
      type: 'EDIT_DRAFT',
      draft_id: draft(response).draft_id,
      version: draft(response).version,
      changes,
    },
  });
  const changePayload = editPayload(initial, { amount: 30000000, reference: 'tien cho' });
  const insufficient = await post(editable, changePayload);
  assert.equal(insufficient.phase, 'NEED_EDIT');
  assert.ok(insufficient.assistant_message.blocks.some((b) => b.tb_code === 'TB-18'));
  const funded = await post(
    editable,
    editPayload(insufficient, { source_account_ref: 'source-reserve' }),
  );
  assert.equal(funded.phase, 'ENOUGH_INFO');
  assert.deepEqual(await post(editable, changePayload), insufficient);
  const staleEdit = await call('POST', `/sami/v1/chats/${editable}/messages`, {
    ...changePayload,
    client_msg_id: randomUUID(),
  });
  assert.equal(staleEdit.status, 409);
  const limited = await post(editable, editPayload(funded, { amount: 60000000 }));
  assert.equal(limited.phase, 'NEED_EDIT');
  assert.ok(limited.assistant_message.blocks.some((b) => b.tb_code === 'TB-17'));
  const cancelledPayload = text('thôi không chuyển nữa');
  const cancelled = await post(editable, cancelledPayload);
  assert.equal(cancelled.phase, 'CHAT');
  assert.equal(cancelled.assistant_message.active_draft, null);
  assert.deepEqual(await post(editable, cancelledPayload), cancelled);
  const cancelHistory = await call('GET', `/sami/v1/chats/${editable}/messages?limit=2`);
  assert.equal(cancelHistory.data.items.at(-1).active_draft, null);
  const fresh = await post(editable, text('500k'));
  assert.notEqual(draft(fresh).draft_id, draft(initial).draft_id);
  assert.equal(draft(fresh).target_account, null);
  const riskChat = await open();
  const risk = await post(riskChat, text('Chuyển VCB STK 0999999998 500k'));
  assert.equal(risk.phase, 'CHAT');
  assert.equal(risk.assistant_message.active_draft, null);
  assert.ok(risk.assistant_message.blocks.some((b) => b.tb_code === 'TB-NEW-SAFE'));
  const neutralChat = await open();
  const neutral = await post(neutralChat, text('Chuyển mẹ 500k'));
  const none = await post(neutralChat, text('ok'));
  assert.equal(draft(none).amount, 500000);
  assert.equal(draft(none).draft_id, draft(neutral).draft_id);
  const unrelated = await post(neutralChat, text('thời tiết hôm nay thế nào'));
  assert.equal(unrelated.phase, 'CHAT');
  assert.equal(draft(unrelated).amount, 500000);
  const ocrChat = await open();
  const ocrBytes = await readFile(
    new URL('../contracts/fixtures/images/transfer-details.png', import.meta.url),
  );
  const ocr = await post(ocrChat, {
    client_msg_id: randomUUID(),
    type: 'IMAGE',
    image: { media_type: 'image/png', data_base64: ocrBytes.toString('base64') },
  });
  assert.equal(ocr.phase, 'ENOUGH_INFO');
  assert.ok(!Object.hasOwn(draft(ocr), 'field_states'));
  const dailyChat = await open('demo-bob');
  const daily = await post(dailyChat, text('Chuyển mẹ 30tr'), 'demo-bob');
  assert.equal(daily.phase, 'NEED_EDIT');
  assert.ok(daily.assistant_message.blocks.some((b) => b.tb_code === 'TB-17'));
  log(
    'SRS amounts, typed edits, balances/limits/risk, cancellation, none/other and fixture OCR through Spring AI',
  );

  const imageCapChat = await open();
  await post(imageCapChat, await image('unrelated-qr'));
  await post(imageCapChat, await image('unrelated-qr'));
  const lastImage = await image('unrelated-qr');
  const capped = await post(imageCapChat, lastImage);
  assert.equal(capped.image_enabled, false);
  assert.deepEqual(await post(imageCapChat, lastImage), capped);
  assert.ok(capped.assistant_message.blocks.some((b) => b.tb_code === 'DEMO-IMAGE-DISABLED'));
  const blockedImage = await call(
    'POST',
    `/sami/v1/chats/${imageCapChat}/messages`,
    await image('vietqr-amount'),
  );
  assert.equal(blockedImage.status, 409);
  assert.equal(blockedImage.data.code, 'IMAGE_DISABLED');
  assert.equal((await post(imageCapChat, text('VCB STK 0123456789 500k'))).phase, 'ENOUGH_INFO');
  log('persisted image attempt cap disables images, preserves replay and keeps text available');

  const partialChoiceChat = await open('demo-duplicate');
  await post(partialChoiceChat, text('Chuyển mẹ tiền chợ'), 'demo-duplicate');
  const partialChoice = await post(partialChoiceChat, text('VCB'), 'demo-duplicate');
  assert.equal(partialChoice.phase, 'NEED_INFO');
  assert.ok(!partialChoice.assistant_message.blocks.some((b) => b.type === 'option_list'));
  const noCancelChat = await open();
  const noCancelInitial = await post(noCancelChat, text('Chuyển mẹ 500k'));
  const negated = await post(noCancelChat, text('không hủy'));
  assert.equal(negated.assistant_message.active_draft.draft_id, draft(noCancelInitial).draft_id);
  const namedHuy = await post(noCancelChat, text('chuyển cho Huy 500k'));
  assert.notEqual(namedHuy.assistant_message.active_draft, null);
  assert.notEqual(draft(namedHuy).draft_id, draft(noCancelInitial).draft_id);
  assert.equal(draft(namedHuy).target_bank, null);
  log(
    'review regressions: partial recipient choices expire and negated cancellation/person names stay safe',
  );

  assert.equal((await call('DELETE', `/sami/v1/chats/${id}`)).status, 204);
  assert.equal((await call('POST', `/sami/v1/chats/${id}/messages`, text('500k'))).status, 404);
  log('closed session cannot accept another turn');
  console.log('HTTP smoke completed against running Chat + separate AI mock.');
} finally {
  for (const { id, owner } of opened)
    await call('DELETE', `/sami/v1/chats/${id}`, null, owner).catch(() => {});
}
