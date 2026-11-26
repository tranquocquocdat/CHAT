import { mkdir, readFile, writeFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const output = new URL('postman/', root);
const json = (value) => JSON.stringify(value, null, 2);
const event = (listen, script) => ({
  listen, script: { type: 'text/javascript', exec: `(() => {\n${script}\n})();`.split('\n') },
});
const status = (code) => `pm.test('HTTP ${code}', () => pm.response.to.have.status(${code}));`;
const parsed = 'const data = pm.response.json();';
const api = '/sami/v1';
const messages = `${api}/chats/{{samiChatId}}/messages`;
const turn = (suffix) => `{{samiRunId}}-${suffix}`;
const text = (suffix, value) => ({ client_msg_id: turn(suffix), type: 'TEXT', text: value, language: 'vi' });
const edit = (suffix, changes, version = '{{samiDraftVersion}}') => ({
  client_msg_id: turn(suffix), type: 'ACTION',
  action: { type: 'EDIT_DRAFT', draft_id: '{{samiDraftId}}', version, changes },
});
const image = (suffix, variable, caption) => ({
  client_msg_id: turn(suffix), type: 'IMAGE', language: 'vi',
  ...(caption ? { text: caption } : {}),
  image: { media_type: 'image/png', data_base64: `{{${variable}}}` },
});
const saveDraft = `
const user = data.messages?.find(m => m.role === 'USER');
const sami = data.messages?.find(m => m.role === 'SAMI');
const draft = sami?.draft;
pm.test('Saved user and Sami messages', () => {
  pm.expect(data.messages).to.have.length(2);
  pm.expect(data.messages.map(m => m.role)).to.deep.eql(['USER', 'SAMI']);
  pm.expect(user.message_id).to.be.a('string').and.not.empty;
  pm.expect(sami.message_id).to.be.a('string').and.not.empty;
  pm.expect(sami).to.have.property('draft');
});
pm.test('Current review draft', () => pm.expect(draft).to.be.an('object'));
if (draft) {
  pm.collectionVariables.set('samiDraftId', draft.draft_id);
  pm.collectionVariables.set('samiDraftVersion', draft.version);
}
`;
const success = (checks = '') => `${status(200)}\n${parsed}\n${saveDraft}\n${checks}`;
const ready = (amount, type = 'transfer.domestic') => `
pm.test('Complete ${type} review', () => {
  pm.expect(draft.task_type).to.eql('${type}');
  pm.expect(draft.status).to.eql('PENDING_CONFIRM');
  pm.expect(draft.missing_fields).to.deep.eql([]);
  pm.expect(draft.amount).to.eql(${amount});
});`;
const sessionKeys = ['samiChatId', 'samiDraftId', 'samiDraftVersion', 'samiCursor', 'samiOldestSequence', 'samiFirstDraftId', 'samiFirstVersion', 'samiReplay', 'samiEditBaseVersion'];
const reset = `${json(sessionKeys)}.forEach(key => pm.collectionVariables.unset(key));`;

function request(name, method, path, description, { body, tests = '', before = '', token } = {}) {
  const queryAt = path.indexOf('?');
  const result = {
    name, request: {
      method, header: body ? [{ key: 'Content-Type', value: 'application/json' }] : [],
      url: {
        raw: `{{samiBaseUrl}}${path}`, host: ['{{samiBaseUrl}}'],
        path: path.slice(1, queryAt < 0 ? undefined : queryAt).split('/'),
        ...(queryAt < 0 ? {} : { query: [...new URLSearchParams(path.slice(queryAt + 1))].map(([key, value]) => ({ key, value })) }),
      }, description,
    }, event: [], response: [],
  };
  if (token) result.request.auth = { type: 'bearer', bearer: [{ key: 'token', value: token, type: 'string' }] };
  if (body) result.request.body = {
    mode: 'raw', raw: json(body).replace(/"({{sami(?:DraftVersion|EditBaseVersion)}})"/g, '$1'),
    options: { raw: { language: 'json' } },
  };
  if (before) result.event.push(event('prerequest', before));
  if (tests) result.event.push(event('test', tests));
  return result;
}
const open = (name = '01 - Open session') => request(name, 'POST', `${api}/chats`, 'Creates a new session. Run each folder in order.', {
  before: `${reset}\npm.collectionVariables.set('samiRunId', pm.variables.replaceIn('{{$guid}}'));`,
  tests: `${status(201)}\n${parsed}
pm.test('Open envelope and greeting', () => {
  pm.expect(Object.keys(data).sort()).to.deep.eql(['chat_id','messages','config'].sort());
  pm.expect(data.messages).to.be.an('array').and.not.empty;
  pm.expect(data.messages[0].role).to.eql('SAMI');
  pm.expect(data.messages[0].draft).to.eql(null);
  pm.expect(data.config.image_enabled).to.eql(true);
});
if (data.chat_id) pm.collectionVariables.set('samiChatId', data.chat_id);`,
});
const close = (name = 'Close session') => request(name, 'DELETE', `${api}/chats/{{samiChatId}}`, 'Ends this folder’s session.', { tests: `${status(204)}\nif(pm.response.code === 204){${reset}}` });
const history = (name, older = false) => request(name, 'GET', messages + '?limit=2' + (older ? '&before={{samiCursor}}' : ''), 'Keyset history, chronological items. POST and GET share message IDs.', {
  tests: `${status(200)}\n${parsed}
pm.test('Cursor page', () => {
  pm.expect(Object.keys(data).sort()).to.deep.eql(['items','next_cursor','has_more'].sort());
  pm.expect(data.items).to.have.length(2);
  pm.expect(data.items[0].sequence).to.be.below(data.items[1].sequence);
  ${older ? "pm.expect(data.items.at(-1).sequence).to.be.below(Number(pm.collectionVariables.get('samiOldestSequence')));" : ''}
  for(const message of data.items) if(message.role === 'SAMI') pm.expect(message).to.have.property('draft');
});
pm.collectionVariables.set('samiCursor', data.next_cursor || '');
pm.collectionVariables.set('samiOldestSequence', data.items[0].sequence);`,
});
const amountPayload = text('amount', '500k');
const main = {
  name: '01 - Transfer: mother, amount, retry, form edit, history',
  item: [
    request('01 - Demo directory', 'GET', `${api}/demo/catalog`, 'Fake banks, source accounts and saved beneficiaries.', { tests: `${status(200)}\n${parsed}\npm.test('Fixture directory', () => { pm.expect(data.banks).to.be.an('array').and.not.empty; pm.expect(data.beneficiaries).to.be.an('array').and.not.empty; });` }),
    open('02 - Open session'),
    request('03 - Chuyển mẹ tiền chợ', 'POST', messages, 'Azure interprets text. Chat resolves mother and asks for the missing amount.', {
      body: text('transfer', 'Chuyển mẹ tiền chợ'),
      tests: success(`pm.test('Mother found, amount missing', () => {
        pm.expect(draft.task_type).to.eql('transfer.domestic');
        pm.expect(draft.beneficiary_name).to.eql('NGUYEN THI MAI');
        pm.expect(draft.amount).to.eql(null);
        pm.expect(draft.missing_fields).to.include('amount');
      });
      pm.collectionVariables.set('samiFirstDraftId', draft.draft_id);
      pm.collectionVariables.set('samiFirstVersion', draft.version);`),
    }),
    request('04 - 500k', 'POST', messages, 'Supplements the same draft.', {
      body: amountPayload,
      tests: success(`${ready(500000)}
        pm.test('Same draft, newer version', () => {
          pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('samiFirstDraftId'));
          pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('samiFirstVersion')));
        });
        pm.collectionVariables.set('samiReplay', pm.response.text());`),
    }),
    request('05 - Retry identical 500k', 'POST', messages, 'Same client ID and payload; no new messages or draft update.', {
      body: amountPayload,
      tests: `${status(200)}\npm.test('Identical saved response', () => pm.expect(pm.response.json()).to.deep.eql(JSON.parse(pm.collectionVariables.get('samiReplay'))));`,
    }),
    request('06 - Edit amount on form', 'POST', messages, 'Uses current draft ID/version. Form edit does not call AI.', {
      before: "pm.collectionVariables.set('samiFirstVersion', pm.collectionVariables.get('samiDraftVersion'));",
      body: edit('edit-amount', { amount: 600000 }),
      tests: success(`${ready(600000)}\npm.test('Edit increases version', () => pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('samiFirstVersion'))));`),
    }),
    history('07 - Newest history, limit 2'), history('08 - Older history'), close('09 - Close session'),
  ],
};
const qrAmount = {
  name: '02 - Image: VietQR with amount', item: [open(), request('02 - Original QR PNG to Azure', 'POST', messages, 'Azure owns QR decoding; Chat consumes the typed AI qr_transfer result. No local QR decoding or fallback.', {
    body: image('qr-amount', 'samiVietqrAmountBase64'),
    tests: success(`${ready(500000)}\npm.test('QR recipient lookup', () => { pm.expect(draft.target_account).to.eql('0123456789'); pm.expect(draft.beneficiary_name).to.eql('NGUYEN VAN CUONG'); });`),
  }), close('03 - Close session')],
};
const qrNoAmount = {
  name: '03 - Image: VietQR without amount, then text', item: [open(), request('02 - QR without amount', 'POST', messages, 'The QR does not supply an amount. The returned draft keeps amount null.', {
    body: image('qr-no-amount', 'samiVietqrNoAmountBase64'),
    tests: success(`pm.test('Amount remains missing', () => { pm.expect(draft.target_account).to.eql('0123456789'); pm.expect(draft.amount).to.eql(null); pm.expect(draft.missing_fields).to.include('amount'); });
    pm.collectionVariables.set('samiFirstDraftId', draft.draft_id);`),
  }), request('03 - Supplement 500k', 'POST', messages, 'Text is sent to Azure and fills the same draft.', {
    body: text('qr-fill', '500k'),
    tests: success(`${ready(500000)}\npm.test('Same QR draft', () => pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('samiFirstDraftId')));`),
  }), close('04 - Close session')],
};
const printed = {
  name: '04 - Image: printed transfer details', item: [open(), request('02 - Printed bank, account and amount', 'POST', messages, 'Original image is interpreted by Azure. Chat validates image candidates and performs name inquiry.', {
    body: image('printed', 'samiPrintedTransferBase64'), tests: success(`${ready(500000)}\npm.test('Printed account', () => pm.expect(draft.target_account).to.eql('0123456789'));`),
  }), close('03 - Close session')],
};
const topupPayload = text('topup-fill', '50k');
const topup = {
  name: '05 - Topup: supplement, retry, form edit, history', item: [open(),
    request('02 - Nạp cho số 0981234567', 'POST', messages, 'Creates a mobile.topup draft with missing amount.', {
      body: text('topup-phone', 'Nạp cho số 0981234567'), tests: success(`pm.test('Phone preserved; amount missing', () => { pm.expect(draft.task_type).to.eql('mobile.topup'); pm.expect(draft.phone_number).to.eql('0981234567'); pm.expect(draft.amount).to.eql(null); });\npm.collectionVariables.set('samiFirstDraftId', draft.draft_id);`),
    }),
    request('03 - 50k', 'POST', messages, 'Completes the same topup review draft.', {
      body: topupPayload, tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Same topup draft', () => pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('samiFirstDraftId')));\npm.collectionVariables.set('samiReplay', pm.response.text());`),
    }),
    request('04 - Retry identical 50k', 'POST', messages, 'No new messages or version.', { body: topupPayload, tests: `${status(200)}\npm.test('Replay', () => pm.expect(pm.response.json()).to.deep.eql(JSON.parse(pm.collectionVariables.get('samiReplay'))));` }),
    request('05 - Edit phone and amount', 'POST', messages, 'Direct form edit, no correction heuristics.', {
      body: edit('topup-edit', { phone_number: '0912345678', amount: 100000 }),
      tests: success(`${ready(100000, 'mobile.topup')}\npm.test('Edited phone and provider', () => { pm.expect(draft.phone_number).to.eql('0912345678'); pm.expect(draft.provider_code).to.eql('VINAPHONE'); });`),
    }), history('06 - Topup history, limit 2'), close('07 - Close session'),
  ],
};
const oneShot = {
  name: '06 - Topup: one-shot review', item: [open(), request('02 - Nạp 50k cho số 0981234567', 'POST', messages, 'One Azure request yields phone and denomination; Chat applies fixture provider, fee and limits.', {
    body: text('topup-one-shot', 'Nạp 50k cho số 0981234567'),
    tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Phone', () => pm.expect(draft.phone_number).to.eql('0981234567'));`),
  }), close('03 - Close session')],
};
const topupImage = {
  name: '07 - Topup: printed image review', item: [open(), request('02 - Original topup image to Azure', 'POST', messages, 'Azure extracts phone and denomination from the printed fixture. No local OCR or image fallback.', {
    body: image('topup-image', 'samiPrintedTopupBase64'),
    tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Image phone', () => pm.expect(draft.phone_number).to.eql('0981234567'));`),
  }), close('03 - Close session')],
};
const negativePayload = text('negative-original', 'Chuyển mẹ 500k tiền chợ');
const negative = {
  name: '08 - Basic errors: ID conflict, stale edit, ownership, cursor', item: [open(),
    request('02 - Create a complete draft', 'POST', messages, 'Base state for negative checks.', { body: negativePayload, tests: success(ready(500000)) }),
    request('03 - Changed payload with same client ID', 'POST', messages, 'Expected conflict.', {
      body: { ...negativePayload, text: 'Chuyển mẹ 600k tiền chợ' }, tests: `${status(409)}\n${parsed}\npm.test('IDEMPOTENCY_CONFLICT', () => pm.expect(data.code).to.eql('IDEMPOTENCY_CONFLICT'));`,
    }),
    request('04 - Stale form version', 'POST', messages, 'Expected conflict; current draft remains unchanged.', { body: edit('stale', { amount: 600000 }, 999999), tests: `${status(409)}\n${parsed}\npm.test('STALE_DRAFT', () => pm.expect(data.code).to.eql('STALE_DRAFT'));` }),
    request('05 - Other owner reads this session', 'GET', messages + '?limit=2', 'Expected 404 for demo-bob.', { token: 'demo-bob', tests: status(404) }),
    request('06 - Invalid history cursor', 'GET', messages + '?limit=2&before=invalid-cursor', 'Expected 400.', { tests: `${status(400)}\n${parsed}\npm.test('INVALID_CURSOR', () => pm.expect(data.code).to.eql('INVALID_CURSOR'));` }),
    close('07 - Close session'),
  ],
};
const imageVariables = await Promise.all([
  ['samiVietqrAmountBase64', 'contracts/fixtures/vietqr/vietqr-amount.png'],
  ['samiVietqrNoAmountBase64', 'contracts/fixtures/vietqr/vietqr-no-amount.png'],
  ['samiPrintedTransferBase64', 'contracts/fixtures/images/transfer-details.png'],
  ['samiPrintedTopupBase64', 'contracts/fixtures/vietqr/topup-details.png'],
].map(async ([key, path]) => ({ key, value: (await readFile(new URL(path, root))).toString('base64'), type: 'string' })));
const collection = {
  info: {
    _postman_id: 'f92d482e-2a4c-4d30-9f85-b5a285691f9a', name: 'SAMI ChatPay - Local demo (ordered)',
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
    description: 'Local Java Chat Service with Azure AI and fake banking data. Run each folder in order; each opens and closes its session. Responses are chat_id/messages; SAMI messages carry text and draft object/null. Text and original images go to AI, including QR images. Form edits, replay and history remain local. Ends at the review draft. Import SAMI-Local environment; no internal AI key in this collection.',
  },
  auth: { type: 'bearer', bearer: [{ key: 'token', value: '{{samiToken}}', type: 'string' }] },
  variable: [{ key: 'samiBaseUrl', value: 'http://127.0.0.1:8080', type: 'string' }, { key: 'samiToken', value: 'demo-alice', type: 'string' }, ...imageVariables],
  event: [event('test', `
if(pm.response.code === 200 && pm.request.method === 'POST' && pm.request.url.toString().includes('/messages')) {
  const data = pm.response.json();
  pm.test('Fixed message envelope', () => {
    pm.expect(Object.keys(data).sort()).to.deep.eql(['chat_id','messages'].sort());
    pm.expect(data.messages.map(m => m.role)).to.deep.eql(['USER','SAMI']);
    for(const message of data.messages) {
      pm.expect(message).to.not.have.property('blocks');
      pm.expect(message).to.not.have.property('active_draft');
      if(message.role === 'SAMI') pm.expect(message).to.have.property('draft');
    }
  });
}`)],
  item: [main, qrAmount, qrNoAmount, printed, topup, oneShot, topupImage, negative],
};
const environment = {
  id: '3e359dd3-e4ac-4572-a2bf-5ed959835f68', name: 'SAMI Local',
  values: [{ key: 'samiBaseUrl', value: 'http://127.0.0.1:8080', enabled: true, type: 'default' }, { key: 'samiToken', value: 'demo-alice', enabled: true, type: 'default' }],
  _postman_variable_scope: 'environment',
};
await mkdir(output, { recursive: true });
await writeFile(new URL('SAMI-ChatPay.postman_collection.json', output), json(collection) + '\n');
await writeFile(new URL('SAMI-Local.postman_environment.json', output), json(environment) + '\n');
await writeFile(new URL('SAMI-Mobile-Topup.postman_collection.json', output), json({
  ...collection, info: { ...collection.info, _postman_id: '7277624d-93fc-4dda-991c-bb0e5eb80c03', name: 'SAMI Mobile Topup - Local demo (ordered)' },
  variable: collection.variable.filter(v => !imageVariables.some(image => image.key === v.key) || v.key === 'samiPrintedTopupBase64'), item: [topup, oneShot, topupImage],
}) + '\n');
console.log(`Generated ${collection.item.length} folders / ${collection.item.reduce((total, folder) => total + folder.item.length, 0)} requests.`);
