import { mkdir, readFile, writeFile } from 'node:fs/promises';

const localAccessToken = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJkZW1vLWFsaWNlIiwiY3VzdG9tZXJJZCI6ImRlbW8tYWxpY2UiLCJpc3MiOiJzYW1pLWxvY2FsIiwiaWF0IjoxNzk2MTY5NjAwLCJleHAiOjQxMDI0NDQ4MDB9.DnhE_Gl1wfJIEAoC2LNFK1Uu8d6FfaPTeGAXeU9UEwA';

const root = new URL('../', import.meta.url);
const output = new URL('postman/', root);
const json = (value) => JSON.stringify(value, null, 2);
const event = (listen, script) => ({
  listen, script: { type: 'text/javascript', exec: `(() => {\n${script}\n})();`.split('\n') },
});
const status = (code) => `pm.test('HTTP ${code}', () => pm.response.to.have.status(${code}));`;
const parsed = 'const data = pm.response.json();';
const api = '/sami/v1';
const standardHeaders = [
  'Authorization', 'Signature', 'X-RequestTime', 'Content-Type', 'X-DeviceId',
  'X-TraceId', 'X-Nonce', 'X-AppVersion', 'X-Device-Platform', 'X-LanguageCode',
  'X-Forwarded-For', 'User-Agent',
];
const messages = `${api}/chats/{{samiChatId}}/messages`;
// Step labels identify Postman variables only; the value sent to Chat is a plain UUID.
const turn = (step) => `{{samiMessageId_${step}}}`;
const text = (suffix, value) => ({ clientMessageId: turn(suffix), type: 'TEXT', text: value });
const edit = (suffix, changes, version = '{{samiDraftVersion}}') => ({
  requestId: turn(suffix), version, changes,
});
const image = (suffix, variable, caption) => ({
  clientMessageId: turn(suffix), type: 'IMAGE',
  ...(caption ? { text: caption } : {}),
  image: { mediaType: 'image/png', dataBase64: `{{${variable}}}` },
});
const saveDraft = `
const user = data.messages?.find(m => m.role === 'USER');
const sami = data.messages?.find(m => m.role === 'SAMI');
const draft = sami?.draft;
pm.test('Saved user and Sami messages', () => {
  const editing = pm.request.method === 'PATCH';
  pm.expect(data.messages).to.have.length(editing ? 1 : 2);
  pm.expect(data.messages.map(m => m.role)).to.deep.eql(editing ? ['SAMI'] : ['USER', 'SAMI']);
  if (!editing) pm.expect(user.messageId).to.be.a('string').and.not.empty;
  pm.expect(sami.messageId).to.be.a('string').and.not.empty;
  pm.expect(sami).to.have.property('draft');
});
pm.test('Current review draft', () => pm.expect(draft).to.be.an('object'));
if (draft) {
  pm.collectionVariables.set('samiDraftId', draft.draftId);
  pm.collectionVariables.set('samiDraftVersion', draft.version);
}
`;
const success = (checks = '') => `${status(200)}\n${parsed}\n${saveDraft}\n${checks}`;
const ready = (amount, type = 'transfer.domestic') => `
pm.test('Complete ${type} review', () => {
  pm.expect(draft.taskType).to.eql('${type}');
  pm.expect(draft.status).to.eql('PENDING_CONFIRM');
  pm.expect(draft.missingFields).to.deep.eql([]);
  pm.expect(draft.amount).to.eql(${amount});
});`;
const sessionKeys = ['samiChatId', 'samiDraftId', 'samiDraftVersion', 'samiCursor', 'samiOldestMessage', 'samiFirstDraftId', 'samiFirstVersion', 'samiReplay', 'samiEditBaseVersion', 'samiOptionBankCode', 'samiOptionBankName', 'samiOptionAccountNo', 'samiSuggestedAmount', 'samiOptionBaseVersion'];
const reset = `${json(sessionKeys)}.forEach(key => pm.collectionVariables.unset(key));
pm.environment.unset('samiChatId');
Object.keys(pm.collectionVariables.toObject()).filter(key => key.startsWith('samiMessageId_')).forEach(key => pm.collectionVariables.unset(key));`;

function request(name, method, path, description, { body, tests = '', before = '', token, reuseMessageId = false } = {}) {
  if (body?.requestId && body.changes) { method = 'PATCH'; path = `${api}/chats/{{samiChatId}}/drafts/{{samiDraftId}}`; description = 'Typed draft update; no AI and no USER message. Keep requestId/version/body on retry.'; }
  const queryAt = path.indexOf('?');
  const result = {
    name, request: {
      method, header: standardHeaders.map(key => ({
        key, value: key === 'Authorization' ? (token ? 'Bearer ' + token : 'Bearer {{AccessToken}}')
          : key === 'Content-Type' ? 'application/json' : '{{' + key + '}}',
      })),
      url: {
        raw: `{{samiBaseUrl}}${path}`, host: ['{{samiBaseUrl}}'],
        path: path.slice(1, queryAt < 0 ? undefined : queryAt).split('/'),
        ...(queryAt < 0 ? {} : { query: [...new URLSearchParams(path.slice(queryAt + 1))].map(([key, value]) => ({ key, value })) }),
      }, description,
    }, event: [], response: [],
  };
  result.request.auth = { type: 'noauth' }; // Authorization is explicit; avoid a second inherited header.
  if (body) result.request.body = {
    mode: 'raw', raw: json(body).replace(/"({{sami(?:DraftVersion|EditBaseVersion|OptionBaseVersion|SuggestedAmount)}})"/g, '$1'),
    options: { raw: { language: 'json' } },
  };
  const messageVariable = (body?.clientMessageId || body?.requestId)?.match(/^\{\{(samiMessageId_[^}]+)\}\}$/)?.[1];
  if (messageVariable) {
    const prepareId = reuseMessageId
      ? `if (!pm.collectionVariables.get('${messageVariable}')) throw new Error('Run the original message request before retrying.');`
      : `pm.collectionVariables.set('${messageVariable}', pm.variables.replaceIn('{{$guid}}'));`;
    before = `${prepareId}\n${before}`;
  }
  if (before) result.event.push(event('prerequest', before));
  if (tests) result.event.push(event('test', tests));
  return result;
}
const open = (name = '01 - Open session', token) => request(name, 'POST', `${api}/chats`, 'Creates a new session. Run each folder in order.', {
  token,
  before: reset,
  tests: `${status(201)}\n${parsed}
pm.test('Open envelope and greeting', () => {
  pm.expect(Object.keys(data).sort()).to.deep.eql(['chatId','messages','config'].sort());
  pm.expect(data.messages).to.be.an('array').and.not.empty;
  pm.expect(data.messages[0].role).to.eql('SAMI');
  pm.expect(data.messages[0].draft).to.eql(null);
  const language = String(pm.variables.get('X-LanguageCode') || 'vi').toLowerCase().split('-')[0];
  pm.expect(data.messages[0].text).to.match(language === 'en' ? /^Hello!/ : /^Xin chào!/);
  pm.expect(data.messages[0].text).to.not.include(language === 'en' ? 'Xin chào!' : 'Hello!');
  pm.expect(data.config.imageEnabled).to.eql(true);
});
if (pm.response.code === 201 && data.chatId) {
  pm.collectionVariables.set('samiChatId', data.chatId);
  pm.environment.set('samiChatId', data.chatId);
}`,
});
const close = (name = 'Close session', token) => request(name, 'DELETE', `${api}/chats/{{samiChatId}}`, 'Ends this folder’s session.', { token, tests: `${status(204)}\nif(pm.response.code === 204){${reset}}` });
const history = (name, older = false) => request(name, 'GET', messages + '?limit=2' + (older ? '&before={{samiCursor}}' : ''), 'Keyset history, chronological items. POST and GET share message IDs.', {
  tests: `${status(200)}\n${parsed}
pm.test('Cursor page', () => {
  pm.expect(Object.keys(data).sort()).to.deep.eql(['items','nextCursor','hasMore'].sort());
  pm.expect(data.items).to.have.length(2);
  const order = (a,b) => Date.parse(a.createdAt)-Date.parse(b.createdAt) || (a.messageId < b.messageId ? -1 : a.messageId > b.messageId ? 1 : 0);
  pm.expect(order(data.items[0],data.items[1])).to.be.below(0);
  data.items.forEach(message => pm.expect(message).to.not.have.property('sequence'));
  ${older ? "pm.expect(order(data.items.at(-1),JSON.parse(pm.collectionVariables.get('samiOldestMessage')))).to.be.below(0);" : ''}
  for(const message of data.items) if(message.role === 'SAMI') pm.expect(message).to.have.property('draft');
});
pm.collectionVariables.set('samiCursor', data.nextCursor || '');
pm.collectionVariables.set('samiOldestMessage', JSON.stringify(data.items[0]));`,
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
        pm.expect(draft.taskType).to.eql('transfer.domestic');
        pm.expect(draft.beneficiaryName).to.eql('NGUYEN THI MAI');
        pm.expect(draft.amount).to.eql(null);
        pm.expect(draft.missingFields).to.include('amount');
      });
      pm.collectionVariables.set('samiFirstDraftId', draft.draftId);
      pm.collectionVariables.set('samiFirstVersion', draft.version);`),
    }),
    request('04 - 500k', 'POST', messages, 'Supplements the same draft.', {
      body: amountPayload,
      tests: success(`${ready(500000)}
        pm.test('Same draft, newer version', () => {
          pm.expect(draft.draftId).to.eql(pm.collectionVariables.get('samiFirstDraftId'));
          pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('samiFirstVersion')));
        });
        pm.collectionVariables.set('samiReplay', pm.response.text());`),
    }),
    request('05 - Retry identical 500k', 'POST', messages, 'Same client ID and payload; no new messages or draft update.', {
      reuseMessageId: true,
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
    tests: success(`${ready(500000)}\npm.test('QR recipient lookup', () => { pm.expect(draft.targetAccount).to.eql('0123456789'); pm.expect(draft.beneficiaryName).to.eql('NGUYEN VAN CUONG'); });`),
  }), close('03 - Close session')],
};
const qrNoAmount = {
  name: '03 - Image: VietQR without amount, then text', item: [open(), request('02 - QR without amount', 'POST', messages, 'The QR does not supply an amount. The returned draft keeps amount null.', {
    body: image('qr-no-amount', 'samiVietqrNoAmountBase64'),
    tests: success(`pm.test('Amount remains missing', () => { pm.expect(draft.targetAccount).to.eql('0123456789'); pm.expect(draft.amount).to.eql(null); pm.expect(draft.missingFields).to.include('amount'); });
    pm.collectionVariables.set('samiFirstDraftId', draft.draftId);`),
  }), request('03 - Supplement 500k', 'POST', messages, 'Text is sent to Azure and fills the same draft.', {
    body: text('qr-fill', '500k'),
    tests: success(`${ready(500000)}\npm.test('Same QR draft', () => pm.expect(draft.draftId).to.eql(pm.collectionVariables.get('samiFirstDraftId')));`),
  }), close('04 - Close session')],
};
const printed = {
  name: '04 - Image: printed transfer details', item: [open(), request('02 - Printed bank, account and amount', 'POST', messages, 'Original image is interpreted by Azure. Chat validates image candidates and performs name inquiry.', {
    body: image('printed', 'samiPrintedTransferBase64'), tests: success(`${ready(500000)}\npm.test('Printed account', () => pm.expect(draft.targetAccount).to.eql('0123456789'));`),
  }), close('03 - Close session')],
};
const topupPayload = text('topup-fill', '50k');
const topup = {
  name: '05 - Topup: supplement, retry, form edit, history', item: [open(),
    request('02 - Nạp cho số 0981234567', 'POST', messages, 'Creates a mobile.topup draft with missing amount.', {
      body: text('topup-phone', 'Nạp cho số 0981234567'), tests: success(`pm.test('Phone preserved; amount missing', () => { pm.expect(draft.taskType).to.eql('mobile.topup'); pm.expect(draft.phoneNumber).to.eql('0981234567'); pm.expect(draft.amount).to.eql(null); });\npm.collectionVariables.set('samiFirstDraftId', draft.draftId);`),
    }),
    request('03 - 50k', 'POST', messages, 'Completes the same topup review draft.', {
      body: topupPayload, tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Same topup draft', () => pm.expect(draft.draftId).to.eql(pm.collectionVariables.get('samiFirstDraftId')));\npm.collectionVariables.set('samiReplay', pm.response.text());`),
    }),
    request('04 - Retry identical 50k', 'POST', messages, 'No new messages or version.', { reuseMessageId: true, body: topupPayload, tests: `${status(200)}\npm.test('Replay', () => pm.expect(pm.response.json()).to.deep.eql(JSON.parse(pm.collectionVariables.get('samiReplay'))));` }),
    request('05 - Edit phone and amount', 'POST', messages, 'Direct form edit, no correction heuristics.', {
      body: edit('topup-edit', { phoneNumber: '0912345678', amount: 100000 }),
      tests: success(`${ready(100000, 'mobile.topup')}\npm.test('Edited phone and provider', () => { pm.expect(draft.phoneNumber).to.eql('0912345678'); pm.expect(draft.providerCode).to.eql('VINAPHONE'); });`),
    }), history('06 - Topup history, limit 2'), close('07 - Close session'),
  ],
};
const oneShot = {
  name: '06 - Topup: one-shot review', item: [open(), request('02 - Nạp 50k cho số 0981234567', 'POST', messages, 'One Azure request yields phone and denomination; Chat applies fixture provider, fee and limits.', {
    body: text('topup-one-shot', 'Nạp 50k cho số 0981234567'),
    tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Phone', () => pm.expect(draft.phoneNumber).to.eql('0981234567'));`),
  }), close('03 - Close session')],
};
const topupImage = {
  name: '07 - Topup: printed image review', item: [open(), request('02 - Original topup image to Azure', 'POST', messages, 'Azure extracts phone and denomination from the printed fixture. No local OCR or image fallback.', {
    body: image('topup-image', 'samiPrintedTopupBase64'),
    tests: success(`${ready(50000, 'mobile.topup')}\npm.test('Image phone', () => pm.expect(draft.phoneNumber).to.eql('0981234567'));`),
  }), close('03 - Close session')],
};
const negativePayload = text('negative-original', 'Chuyển mẹ 500k tiền chợ');
const negative = {
  name: '08 - Basic errors: ID conflict, stale edit, ownership, cursor', item: [open(),
    request('02 - Create a complete draft', 'POST', messages, 'Base state for negative checks.', { body: negativePayload, tests: success(ready(500000)) }),
    request('03 - Changed payload with same client ID', 'POST', messages, 'Expected conflict.', {
      reuseMessageId: true,
      body: { ...negativePayload, text: 'Chuyển mẹ 600k tiền chợ' }, tests: `${status(409)}\n${parsed}\npm.test('IDEMPOTENCY_CONFLICT', () => pm.expect(data.errors[0].code).to.eql('IDEMPOTENCY_CONFLICT'));`,
    }),
    request('04 - Stale form version', 'POST', messages, 'Expected conflict; current draft remains unchanged.', { body: edit('stale', { amount: 600000 }, 999999), tests: `${status(409)}\n${parsed}\npm.test('STALE_DRAFT', () => pm.expect(data.errors[0].code).to.eql('STALE_DRAFT'));` }),
    request('05 - Other owner reads this session', 'GET', messages + '?limit=2', 'Expected 404 for demo-bob.', { token: 'demo-bob', tests: status(404) }),
    request('06 - Invalid history cursor', 'GET', messages + '?limit=2&before=invalid-cursor', 'Expected 400.', { tests: `${status(400)}\n${parsed}\npm.test('INVALID_CURSOR', () => pm.expect(data.errors[0].code).to.eql('INVALID_CURSOR'));` }),
    request('07 - Reject non-UUID client ID', 'POST', messages, 'Canonical lowercase UUID required; reject before calling AI.', {
      body: { clientMessageId: 'not-a-uuid', type: 'TEXT', text: 'Chuyển mẹ 500k' }, tests: status(400),
    }),
    close('08 - Close session'),
  ],
};
const beneficiaryChoicePayload = edit('beneficiary-pick', { bankCode: '{{samiOptionBankCode}}', accountNo: '{{samiOptionAccountNo}}' }, '{{samiOptionBaseVersion}}');
function beneficiaryFolder(name, token, question) { return {
  name, item: [
    open('01 - Open recipient-choice session', token),
    request('02 - Request transfer with ambiguous mother', 'POST', messages, 'Only contextual recipient choices; no automatic selection.', {
      token, body: text('beneficiary-question', question),
      tests: success(`pm.test('Recipient choices', () => { pm.expect(draft.beneficiaryOptions).to.have.length.above(1); pm.expect(draft.beneficiaryName).to.eql(null); pm.expect(draft.status).to.eql('PENDING_INPUT'); });
const first = draft.beneficiaryOptions[0];
pm.collectionVariables.set('samiOptionBaseVersion', draft.version);
pm.collectionVariables.set('samiOptionBankCode', first.bankCode);
pm.collectionVariables.set('samiOptionBankName', first.bankName);
pm.collectionVariables.set('samiOptionAccountNo', first.accountNo);`),
    }),
    request('03 - Select the first recipient option', 'POST', messages, 'Selection fills the composer and sends readable TEXT through AI; Chat validates the recipient.', {
      token, body: beneficiaryChoicePayload,
      tests: success(`${ready(500000)}
pm.test('Selection resolved', () => { pm.expect(draft.beneficiaryOptions).to.deep.eql([]); pm.expect(draft.beneficiaryName).to.be.a('string').and.not.empty; });
pm.collectionVariables.set('samiReplay', pm.response.text());`),
    }),
    request('04 - Retry the original recipient selection', 'POST', messages, 'Same UUID and original text payload.', {
      token, body: beneficiaryChoicePayload, reuseMessageId: true,
      tests: `${status(200)}\npm.test('Identical replay', () => pm.expect(pm.response.json()).to.deep.eql(JSON.parse(pm.collectionVariables.get('samiReplay'))));`,
    }),
    request('05 - Read the original choice snapshot', 'GET', messages + '?limit=20', 'Historical choices are preserved as returned.', {
      token, tests: `${status(200)}\n${parsed}\npm.test('Options in history', () => pm.expect(data.items.some(m => m.draft?.beneficiaryOptions?.length > 1)).to.eql(true));`,
    }),
    close('06 - Close session', token),
  ],
}; }
const beneficiaryChoices = beneficiaryFolder('09 - Beneficiary options: duplicate name, select, replay, history', 'demo-duplicate', 'Chuyển mẹ 500k');
const cuongChoices = beneficiaryFolder('12 - Transfer: two recipients named Cuong, select, replay, history', undefined, 'Chuyển anh Cường 500k');
const defaultTopup = {
  name: '10 - Topup options: missing amount, suggested choice, history', item: [
    open(),
    request('02 - Ask to top up without denomination', 'POST', messages, 'The default is only a hint; amount remains null.', {
      body: text('topup-suggestion', 'Nạp cho số 0981234567'),
      tests: success(`pm.test('Hint only', () => { pm.expect(draft.amount).to.eql(null); pm.expect(draft.status).to.eql('PENDING_INPUT'); pm.expect(draft.amountOptions).to.include(draft.defaultAmount); });
pm.collectionVariables.set('samiSuggestedAmount', draft.defaultAmount);
pm.collectionVariables.set('samiOptionBaseVersion', draft.version);`),
    }),
    request('03 - Explicitly choose the suggested denomination', 'POST', messages, 'Customer selection, not automatic prefilling.', {
      body: edit('topup-suggestion-pick', { amount: '{{samiSuggestedAmount}}' }),
      tests: success(`pm.test('Chosen denomination ready', () => { pm.expect(draft.amount).to.eql(Number(pm.collectionVariables.get('samiSuggestedAmount'))); pm.expect(draft.status).to.eql('PENDING_CONFIRM'); });`),
    }),
    history('04 - Latest topup history'), close('05 - Close session'),
  ],
};
const missingRecipient = {
  name: '11 - Transfer: missing bank and account, empty contacts', item: [
    open('01 - Open empty-contact session', 'demo-empty'),
    request('02 - Amount known, missing recipient', 'POST', messages, 'Mobile displays Chat text; no choices when beneficiaryOptions is empty.', {
      token: 'demo-empty', body: text('recipient-empty', 'Chuyển 500k'),
      tests: success(`pm.test('Missing bank and account', () => { pm.expect(draft.status).to.eql('PENDING_INPUT'); pm.expect(draft.missingFields).to.include('bank').and.include('account_no'); pm.expect(draft.amount).to.eql(500000); pm.expect(draft.beneficiaryOptions).to.deep.eql([]); });`),
    }),
    request('03 - Supply bank and account as TEXT', 'POST', messages, 'Chat verifies official name, retains amount and returns the same draft ready for business confirmation.', {
      token: 'demo-empty', body: text('recipient-fill', 'Chuyển đến STK 0123456789 tại Vietcombank'), tests: success(ready(500000)),
    }),
    close('04 - Close session', 'demo-empty'),
  ],
};
const missingPhone = {
  name: '13 - Topup: amount known, missing phone, fill by text', item: [
    open(),
    request('02 - Denomination known, missing phone', 'POST', messages, 'Do not render denomination buttons because amount is already filled, even if amountOptions is nonempty.', {
      body: text('topup-no-phone', 'Nạp 100k'),
      tests: success(`pm.test('Only ask for phone', () => { pm.expect(draft.taskType).to.eql('mobile.topup'); pm.expect(draft.status).to.eql('PENDING_INPUT'); pm.expect(draft.amount).to.eql(100000); pm.expect(draft.missingFields).to.include('phone_number'); pm.expect(draft.phoneNumber).to.eql(null); });`),
    }),
    request('03 - Supply phone as TEXT', 'POST', messages, 'Retain denomination and resolve carrier; redirect only on PENDING_CONFIRM and valid complete data.', {
      body: text('topup-fill-phone', 'Số điện thoại 0981234567'), tests: success(ready(100000, 'mobile.topup')),
    }),
    close('04 - Close session'),
  ],
};
const missingAllTransfer = {
  name: '14 - Transfer: missing amount, account and bank', item: [
    open(),
    request('02 - Transfer without any details', 'POST', messages, 'Chat asks for all three fields; no full address book; Mobile displays Chat text without repeating missing-field hints.', {
      body: text('transfer-no-details', 'Chuyển tiền giúp tôi'),
      tests: success(`pm.test('All three details missing', () => { pm.expect(draft.missingFields).to.include('amount').and.include('account_no').and.include('bank'); pm.expect(draft.beneficiaryOptions).to.deep.eql([]); pm.expect(sami.text).to.include('Số tiền cần chuyển').and.include('Số tài khoản thụ hưởng').and.include('Tên ngân hàng thụ hưởng'); pm.expect(draft.status).to.eql('PENDING_INPUT'); });`),
    }),
    request('03 - Fill bank and account', 'POST', messages, 'Keep the same draft, now ask only for amount.', {
      body: text('transfer-no-details-recipient', 'Chuyển đến STK 0123456789 tại Vietcombank'),
      tests: success(`pm.test('Only amount missing', () => { pm.expect(draft.missingFields).to.deep.eql(['amount']); pm.expect(sami.text).to.eql('Quý khách cung cấp số tiền cần chuyển cho ' + draft.targetAccount + ' tại ' + draft.targetBank.name + ' nhé.'); });`),
    }),
    request('04 - Fill amount', 'POST', messages, 'The same draft is ready after validation.', { body: text('transfer-no-details-amount', '500k'), tests: success(ready(500000)) }),
    close('05 - Close session'),
  ],
};
const missingAllTopup = {
  name: '15 - Topup: missing phone and amount, phone first, choose, retry', item: [
    open(),
    request('02 - Top up without any details', 'POST', messages, 'Render Chat text once. Show denominations only after resolving phone and provider.', {
      body: text('topup-no-details', 'Nạp tiền điện thoại'),
      tests: success(`pm.test('Phone and denomination missing', () => {
        pm.expect(draft.taskType).to.eql('mobile.topup'); pm.expect(draft.status).to.eql('PENDING_INPUT');
        pm.expect(draft.phoneNumber).to.eql(null); pm.expect(draft.amount).to.eql(null);
        pm.expect(draft.missingFields).to.include('phone_number').and.include('amount');
        pm.expect(sami.text).to.include('Số điện thoại').and.include('Mệnh giá (VND)');
      }); pm.collectionVariables.set('samiFirstDraftId', draft.draftId);`),
    }),
    request('03 - Supply phone and display denominations', 'POST', messages, 'Default amount is only a hint.', {
      body: text('topup-no-details-phone', 'Nạp vào số điện thoại 0981234567'),
      tests: success(`pm.test('Same draft, explicit denomination needed', () => {
        pm.expect(draft.draftId).to.eql(pm.collectionVariables.get('samiFirstDraftId'));
        pm.expect(draft.phoneNumber).to.eql('0981234567'); pm.expect(draft.providerCode).to.be.a('string').and.not.empty;
        pm.expect(draft.amount).to.eql(null); pm.expect(draft.missingFields).to.deep.eql(['amount']);
        pm.expect(draft.amountOptions).to.include(100000);
        pm.collectionVariables.set('samiOptionBaseVersion', draft.version);
      });`),
    }),
    request('04 - Choose 100000 via PATCH', 'POST', messages, 'Fill the composer and automatically send TEXT with a new UUID.', {
      body: edit('topup-no-details-choice', { amount: 100000 }, '{{samiOptionBaseVersion}}'),
      tests: success(ready(100000, 'mobile.topup') + `
        pm.test('Derived total and same draft', () => {
          pm.expect(draft.draftId).to.eql(pm.collectionVariables.get('samiFirstDraftId'));
          pm.expect(draft.totalAmount).to.eql(draft.amount + draft.fee);
        }); pm.collectionVariables.set('samiReplay', JSON.stringify(data));`),
    }),
    request('05 - Retry identical choice', 'POST', messages, 'Keep the exact UUID/body; replay must not update the draft again.', {
      body: edit('topup-no-details-choice', { amount: 100000 }, '{{samiOptionBaseVersion}}'), reuseMessageId: true,
      tests: success(`pm.test('Identical replay', () => pm.expect(data).to.deep.eql(JSON.parse(pm.collectionVariables.get('samiReplay'))));`),
    }),
    history('06 - Latest history'), close('07 - Close session'),
  ],
};
const resultFolder = { name: '16 - Verified transaction result (requires real execution lookup)', item: [
  open(),
  request('02 - Prepare transfer', 'POST', messages, 'Create a ready review draft before executing in the transaction service.', { body: text('result-prepare', 'VCB STK 0123456789 500k'), tests: success(ready(500000)) }),
  request('03 - Reconcile official transactionId', 'POST', `${api}/chats/{{samiChatId}}/drafts/{{samiDraftId}}/result`, 'Set samiTransactionId from the real execution service. Chat does not execute the transfer. Without a trusted lookup adapter this returns 503 RESULT_LOOKUP_UNAVAILABLE and writes no receipt.', {
    body: { requestId: turn('transaction-result'), executedVersion: '{{samiDraftVersion}}', transactionId: '{{samiTransactionId}}' },
    tests: `pm.test('Verified receipt or explicit missing integration', () => {
      const data=pm.response.json();
      if(pm.response.code===503) pm.expect(data.errors[0].code).to.eql('RESULT_LOOKUP_UNAVAILABLE');
      else { pm.response.to.have.status(200); pm.expect(data.messages).to.have.length(1); pm.expect(data.messages[0].role).to.eql(data.messages[0].transaction.taskType === 'mobile.topup' ? 'TOPUP_SYSTEM' : 'TRANSFER_SYSTEM'); pm.expect(data.messages[0].transaction.status).to.be.oneOf(['SUCCEEDED','FAILED']); }
    });`,
  }),
] };
const topupResultFolder = { name: '17 - Topup result: TOPUP_SYSTEM receipt', item: [
  open(),
  request('02 - Prepare topup', 'POST', messages, 'Prepare a topup review draft before confirming.', {
    body: text('topup-result-prepare', 'Nạp 100k cho số 0981234567'), tests: success(ready(100000, 'mobile.topup')),
  }),
  structuredClone(resultFolder.item[2]),
] };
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
    description: 'Local Java Chat Service with Azure AI and fake banking data. Run each folder in order; each opens and closes its session. Responses are chatId/messages; SAMI messages carry text and draft object/null. Text and original images go to AI, including QR images. Form edits, replay and history remain local. Ends at the review draft. Import SAMI-Local environment; no internal AI key in this collection.',
  },
  auth: { type: 'noauth' },
  variable: [{ key: 'samiBaseUrl', value: 'http://127.0.0.1:8080', type: 'string' }, ...[["X-RequestTime",""],["X-TraceId",""],["X-Nonce",""],["AccessToken",localAccessToken],["Signature","demo-not-signed"],["X-DeviceId","demo-postman-device"],["X-AppVersion","1.0.0-demo"],["X-Device-Platform","POSTMAN"],["X-LanguageCode","vi"],["X-Forwarded-For","127.0.0.1"],["User-Agent","SAMI-Postman-Demo"]].map(([key, value]) => ({key, value, type:'string'})), ...imageVariables],
  event: [event('prerequest', `
// The collection owns runtime state; stale environment values must not shadow it.
${json(sessionKeys)}.forEach(key => {
  const value = pm.collectionVariables.get(key);
  if (value !== undefined && value !== null) pm.variables.set(key, value);
});
if (pm.request?.url?.toString().includes('/chats/') && !pm.collectionVariables.get('samiChatId')) {
  throw new Error('Run Open session in this folder first. The previous chat may have been closed.');
}
pm.variables.set('X-RequestTime', new Date().toISOString());
pm.variables.set('X-TraceId', pm.variables.replaceIn('{{$guid}}'));
pm.variables.set('X-Nonce', pm.variables.replaceIn('{{$guid}}'));
// Signature must be provided by the real platform signer. Demo does not sign requests.
`), event('test', `
if(pm.response.code === 200 && pm.request.method === 'POST' && pm.request.url.toString().includes('/messages')) {
  const data = pm.response.json();
  pm.test('Fixed message envelope', () => {
    pm.expect(Object.keys(data).sort()).to.deep.eql(['chatId','messages'].sort());
    pm.expect(data.messages.map(m => m.role)).to.deep.eql(['USER','SAMI']);
    for(const message of data.messages) {
      pm.expect(message).to.not.have.property('clientMessageId');
      pm.expect(message).to.not.have.property('blocks');
      pm.expect(message).to.not.have.property('active_draft');
      if(message.role === 'SAMI') pm.expect(message).to.have.property('draft');
    }
    const sent = JSON.parse(pm.variables.replaceIn(pm.request.body.raw));
    pm.expect(data.messages[0].messageId).to.eql(sent.clientMessageId);
  });
}`)],
  item: [main, qrAmount, qrNoAmount, printed, topup, oneShot, topupImage, negative, beneficiaryChoices, defaultTopup, missingRecipient, cuongChoices, missingPhone, missingAllTransfer, missingAllTopup, resultFolder, topupResultFolder],
};
const environment = {
  id: '3e359dd3-e4ac-4572-a2bf-5ed959835f68', name: 'SAMI Local',
  values: [{ key: 'samiBaseUrl', value: 'http://127.0.0.1:8080', enabled: true, type: 'default' }, ...[["AccessToken",localAccessToken],["Signature","demo-not-signed"],["X-DeviceId","demo-postman-device"],["X-AppVersion","1.0.0-demo"],["X-Device-Platform","POSTMAN"],["X-LanguageCode","vi"],["X-Forwarded-For","127.0.0.1"],["User-Agent","SAMI-Postman-Demo"]].map(([key, value]) => ({ key, value, enabled: true, type: key === 'AccessToken' ? 'secret' : 'default' }))],
  _postman_variable_scope: 'environment',
};
await mkdir(output, { recursive: true });
// Live, fake-banking examples are kept separately so regeneration preserves them.
let examples = [];
try { examples = JSON.parse(await readFile(new URL('examples/mobile-mapping.responses.json', output), 'utf8')); }
catch (error) { if (error.code !== 'ENOENT') throw error; }
for (const folder of collection.item) for (const item of folder.item) {
  item.response = examples.filter(sample => sample.folder === folder.name && sample.name === item.name)
    .map(sample => ({ name: `${sample.code} - ${item.name}`, originalRequest: sample.request,
      status: sample.code === 204 ? 'No Content' : sample.code === 201 ? 'Created' : sample.code === 200 ? 'OK' : sample.code === 404 ? 'Not Found' : sample.code === 409 ? 'Conflict' : 'Bad Request',
      code: sample.code, _postman_previewlanguage: 'json', header: [{key:'Content-Type',value:'application/json'}],
      cookie: [], body: sample.body === null ? '' : json(sample.body) }));
}
await writeFile(new URL('SAMI-ChatPay.postman_collection.json', output), json(collection) + '\n');
await writeFile(new URL('SAMI-Local.postman_environment.json', output), json(environment) + '\n');
await writeFile(new URL('SAMI-Mobile-Topup.postman_collection.json', output), json({
  ...collection, info: { ...collection.info, _postman_id: '7277624d-93fc-4dda-991c-bb0e5eb80c03', name: 'SAMI Mobile Topup - Local demo (ordered)' },
  variable: collection.variable.filter(v => !imageVariables.some(image => image.key === v.key) || v.key === 'samiPrintedTopupBase64'), item: [topup, oneShot, topupImage, defaultTopup, missingPhone, missingAllTopup, topupResultFolder],
}) + '\n');
console.log(`Generated ${collection.item.length} folders / ${collection.item.reduce((total, folder) => total + folder.item.length, 0)} requests.`);
