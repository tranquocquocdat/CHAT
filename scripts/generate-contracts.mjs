import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
const root = fileURLToPath(new URL('../', import.meta.url));
const obj = (properties, required = []) => ({
  type: 'object',
  properties,
  required,
  additionalProperties: false,
});
const str = { type: 'string' };
const text = { type: 'string', minLength: 1 };
const integer = { type: 'integer' };
const nullable = (schema) => ({ anyOf: [schema, { type: 'null' }] });
const list = (items) => ({ type: 'array', items });
const en = (...values) => ({ type: 'string', enum: values });
// Original image only. QR decoding belongs to the remote AI service.
const aiImage = obj({
  image_id: text,
  media_type: en('image/png', 'image/jpeg', 'image/webp'),
  data_base64: text,
}, ['image_id', 'media_type', 'data_base64']);
const question = obj(
  {
    asked_fields: list(str),
    text: str,
    options: list(
      obj({ index: { type: 'integer', minimum: 1 }, label: str, ref: str }, [
        'index',
        'label',
        'ref',
      ]),
    ),
  },
  ['asked_fields', 'text', 'options'],
);
const stateField = obj({ state: en('missing', 'filled', 'error') }, ['state']);
const task = obj({
  task_type: en('transfer.domestic', 'mobile.topup'),
  draft_version: { type: 'integer', minimum: 1 },
  status: en('PENDING_INPUT', 'PENDING_CONFIRM'),
  phase: en('NEED_INFORMATION', 'NEED_CONFIRMATION'),
  fields: obj(Object.fromEntries(['bank', 'account_no', 'amount', 'reference', 'phone_number'].map(k => [k, stateField]))),
  missing: list(str),
  last_question: nullable(question),
}, ['task_type', 'draft_version', 'status', 'phase']);
const message = obj({ text: str, image: nullable(aiImage) });
const aiRequest = obj(
  {
    schema_version: { type: 'integer', const: 1 },
    request_id: text,
    turn_id: text,
    language: nullable(en('vi', 'en')),
    intents_enabled: {
      type: 'array',
      minItems: 1,
      uniqueItems: true,
      items: en('transfer.domestic', 'mobile.topup', 'unknown'),
    },
    message,
    task_state: nullable(task),
    history: obj({
      summary: nullable(str),
      turns: list(
        obj({ role: en('user', 'assistant'), text: str, image_id: str, draft_summary: str }, [
          'role',
          'text',
        ]),
      ),
    }),
  },
  ['request_id', 'turn_id', 'intents_enabled', 'message'],
);
const candidate = (value) =>
  obj({ value, evidence: text, from: en('text', 'image') }, ['value', 'evidence', 'from']);
const aiResponse = obj(
  {
    schema_version: { type: 'integer', const: 1 },
    request_id: text,
    intent: en('transfer.domestic', 'mobile.topup', 'unknown'),
    relation: en('new', 'continue', 'other'),
    change_type: en('fill', 'correction', 'new_recipient', 'cancel', 'none'),
    language: en('vi', 'en'),
    fields: obj({
      bank: list(candidate(str)),
      account_no: list(candidate(str)),
      phone_number: list(candidate(str)),
      amount: list(candidate({ type: 'integer', minimum: 1 })),
      reference: list(candidate(str)),
    }),
    safety: obj({ prompt_attack: { type: 'boolean' }, location: nullable(en('text', 'image')) }, [
      'prompt_attack',
    ]),
    meta: { ...obj({ prompt_version: text }, ['prompt_version']), additionalProperties: true },
    image: nullable(
      obj({
        status: en('OK', 'TIMEOUT', 'ERROR', 'NOT_A_DOCUMENT'),
        description: nullable(str), image_id: str, qr_status: str,
        qr_transfer: nullable(obj({
          bank_bin: nullable(str), account_no: nullable(str),
          amount: nullable({ type: 'integer', minimum: 1 }),
          reference: nullable(str), bank_code_hint: nullable(str),
        })),
      }, [
        'status',
      ]),
    ),
  },
  ['schema_version', 'request_id', 'intent', 'relation', 'change_type', 'language', 'meta'],
);
aiResponse.additionalProperties = true;
const aiError = obj(
  {
    error: obj({ code: str, message: str, retryable: { type: 'boolean' }, request_id: str }, [
      'code',
      'message',
      'retryable',
      'request_id',
    ]),
  },
  ['error'],
);
const jsonContent = (schema) => ({ 'application/json': { schema } });
const ai = {
  openapi: '3.1.0',
  info: {
    title: 'SAMI AI demo subset — locally authored',
    version: '0.3.0-demo',
    description:
      'Local integration subset, not the upstream generated schema. Original images have no locally decoded qr field. image.qr_status and image.qr_transfer are AI-owned response extensions observed on Azure on 2026-11-26. Task state contains field states only, never field values or customer context.',
  },
  paths: {
    '/internal/ai/v1/understand': {
      post: {
        operationId: 'understand',
        security: [{ internalKey: [] }],
        requestBody: {
          required: true,
          content: jsonContent({ $ref: '#/components/schemas/UnderstandRequest' }),
        },
        responses: {
          200: {
            description: 'Verified extraction candidates',
            content: jsonContent({ $ref: '#/components/schemas/UnderstandResponse' }),
          },
          ...Object.fromEntries(
            [400, 401, 413, 422, 503, 504].map((status) => [
              status,
              {
                description: 'AI technical error',
                content: jsonContent({ $ref: '#/components/schemas/AiError' }),
              },
            ]),
          ),
        },
      },
    },
    '/healthz': { get: { responses: { 200: { description: 'AI service is alive' } } } },
  },
  components: {
    securitySchemes: { internalKey: { type: 'apiKey', in: 'header', name: 'X-Internal-Key' } },
    schemas: { UnderstandRequest: aiRequest, UnderstandResponse: aiResponse, AiError: aiError },
  },
};


const changes = obj({
  bank_code: text,
  account_no: { type: 'string', pattern: '^(?=.*[0-9])[A-Za-z0-9]{6,34}$' },
  amount: { type: 'integer', minimum: 1, maximum: 999999999999 },
  reference: { type: 'string', maxLength: 190 },
  source_account_ref: text,
  phone_number: text,
});
changes.minProperties = 1;
const edit = obj(
  {
    type: { const: 'EDIT_DRAFT' },
    draft_id: text,
    version: { type: 'integer', minimum: 1 },
    changes,
  },
  ['draft_id', 'version', 'changes'],
);
const clientRequest = obj(
  {
    client_msg_id: { type: 'string', minLength: 1, maxLength: 128, pattern: '^[A-Za-z0-9._:-]+$' },
    type: en('TEXT', 'IMAGE', 'ACTION'),
    text: nullable({ type: 'string', maxLength: 500 }),
    language: en('vi', 'en'),
    image: nullable(
      obj({ media_type: en('image/png', 'image/jpeg'), data_base64: text }, [
        'media_type',
        'data_base64',
      ]),
    ),
    action: nullable(edit),
  },
  ['client_msg_id', 'type'],
);
clientRequest.allOf = [
  {
    if: { properties: { type: { const: 'TEXT' } } },
    then: {
      required: ['text'],
      properties: {
        text: { type: 'string', minLength: 1, pattern: '\\S' },
        image: { type: 'null' },
        action: { type: 'null' },
      },
    },
  },
  {
    if: { properties: { type: { const: 'IMAGE' } } },
    then: {
      required: ['image'],
      properties: { image: { type: 'object' }, action: { type: 'null' } },
    },
  },
  {
    if: { properties: { type: { const: 'ACTION' } } },
    then: {
      required: ['action'],
      properties: { action: { type: 'object' }, text: { type: 'null' }, image: { type: 'null' } },
    },
  },
];
const draft = obj(
  {
    task_type: { const: 'transfer.domestic' },
    draft_id: text,
    version: { type: 'integer', minimum: 1 },
    status: en('PENDING_INPUT', 'PENDING_CONFIRM'),
    source_account: nullable(obj({ ref: str, display: str }, ['ref', 'display'])),
    target_bank: nullable(obj({ code: str, name: str }, ['code', 'name'])),
    target_account: nullable(str),
    beneficiary_name: nullable(str),
    amount: nullable({ type: 'integer', minimum: 1 }),
    transfer_content: nullable(str),
    missing_fields: list(str),
  },
  [
    'task_type',
    'draft_id',
    'version',
    'status',
    'source_account',
    'target_bank',
    'target_account',
    'beneficiary_name',
    'amount',
    'transfer_content',
    'missing_fields',
  ],
);
const topupDraft = obj(
  {
    task_type: { const: 'mobile.topup' },
    draft_id: text,
    version: { type: 'integer', minimum: 1 },
    status: en('PENDING_INPUT', 'PENDING_CONFIRM'),
    phone_number: nullable(str),
    provider_code: nullable(str),
    provider_name: nullable(str),
    amount: nullable({ type: 'integer', minimum: 1 }),
    fee: { type: 'integer', minimum: 0 },
    total_amount: nullable({ type: 'integer', minimum: 1 }),
    source_account: nullable(obj({ ref: str, display: str }, ['ref', 'display'])),
    missing_fields: list(str),
  },
  [
    'task_type',
    'draft_id',
    'version',
    'status',
    'phone_number',
    'provider_code',
    'provider_name',
    'amount',
    'fee',
    'total_amount',
    'source_account',
    'missing_fields',
  ],
);
const currentDraft = nullable({ oneOf: [
  { $ref: '#/components/schemas/TransferDraft' },
  { $ref: '#/components/schemas/TopupDraft' },
] });
const chatMessage = obj({
  message_id: text,
  sequence: { type: 'integer', minimum: 1 },
  role: en('USER', 'SAMI'),
  created_at: { type: 'string', format: 'date-time' },
  client_msg_id: nullable(str),
  text: nullable(str),
  attachment: nullable(obj({ media_type: str }, ['media_type'])),
  draft: currentDraft,
}, ['message_id', 'sequence', 'role', 'created_at']);
chatMessage.allOf = [{
  if: { properties: { role: { const: 'SAMI' } } },
  then: { required: ['text', 'draft'] },
}];
const turnResponse = obj({
  chat_id: text,
  messages: { ...list(chatMessage), minItems: 2, maxItems: 2 },
}, ['chat_id', 'messages']);
const chatError = obj({ code: text, message: str, retryable: { type: 'boolean' } }, [
  'code',
  'message',
  'retryable',
]);
const chatId = { name: 'chatId', in: 'path', required: true, schema: text };
const errors = Object.fromEntries(
  [400, 401, 404, 409, 413, 415, 503].map((status) => [
    status,
    {
      description: 'Demo error; see README',
      content: jsonContent({ $ref: '#/components/schemas/Error' }),
    },
  ]),
);
const openConfig = obj(
  {
    image_enabled: { type: 'boolean' },
    image_limit_bytes: { type: 'integer' },
    text_limit: { const: 500 },
  },
  ['image_enabled', 'image_limit_bytes', 'text_limit'],
);
const chat = {
  openapi: '3.1.0',
  info: {
    title: 'SAMI ChatPay demo API',
    version: '0.3.0-demo',
    description:
      'Demo-auth tokens require explicit local/demo profile. Stops at a reviewable draft.',
  },
  security: [{ bearerAuth: [] }],
  paths: {
    '/sami/v1/chats': {
      post: {
        operationId: 'openChat',
        responses: {
          201: {
            description: 'Session created with greeting',
            content: jsonContent(
              obj({ chat_id: text, messages: list(chatMessage), config: openConfig }, [
                'chat_id',
                'messages',
                'config',
              ]),
            ),
          },
          ...errors,
        },
      },
    },
    '/sami/v1/chats/{chatId}': {
      delete: {
        operationId: 'closeChat',
        parameters: [chatId],
        responses: { 204: { description: 'Closed; no body' }, ...errors },
      },
    },
    '/sami/v1/chats/{chatId}/messages': {
      post: {
        operationId: 'sendMessage',
        parameters: [chatId],
        requestBody: {
          required: true,
          content: jsonContent({ $ref: '#/components/schemas/MessageRequest' }),
        },
        responses: {
          200: {
            description: 'Committed or replayed result',
            content: jsonContent({ $ref: '#/components/schemas/TurnResponse' }),
          },
          ...errors,
        },
      },
      get: {
        operationId: 'getHistory',
        parameters: [
          chatId,
          {
            name: 'limit',
            in: 'query',
            schema: { type: 'integer', minimum: 1, maximum: 100, default: 20 },
          },
          { name: 'before', in: 'query', schema: str },
        ],
        responses: {
          200: {
            description: 'Chronological page, newest page first',
            content: jsonContent(
              obj(
                {
                  items: list(chatMessage),
                  next_cursor: nullable(str),
                  has_more: { type: 'boolean' },
                },
                ['items', 'next_cursor', 'has_more'],
              ),
            ),
          },
          ...errors,
        },
      },
    },
  },
  components: {
    securitySchemes: { bearerAuth: { type: 'http', scheme: 'bearer' } },
    schemas: {
      MessageRequest: clientRequest,
      Message: chatMessage,
      Draft: { oneOf: [
        { $ref: '#/components/schemas/TransferDraft' },
        { $ref: '#/components/schemas/TopupDraft' },
      ] },
      TransferDraft: draft,
      TopupDraft: topupDraft,
      TurnResponse: turnResponse,
      Error: chatError,
    },
  },
};

const demoCatalog = obj(
  {
    dataset: en('sacompay', 'legacy'),
    accounts: list(
      obj({ ref: text, display: text, balance: { type: 'integer', minimum: 0 } }, [
        'ref',
        'display',
        'balance',
      ]),
    ),
    banks: list(
      obj(
        {
          code: text,
          provider_code: text,
          name: text,
          description: str,
          supported: { type: 'boolean' },
        },
        ['code', 'provider_code', 'name', 'description', 'supported'],
      ),
    ),
    beneficiaries: list(
      obj(
        {
          id: text,
          display_name: text,
          name: text,
          bank_code: text,
          bank_name: text,
          account_no: text,
        },
        ['id', 'display_name', 'name', 'bank_code', 'bank_name', 'account_no'],
      ),
    ),
  },
  ['dataset', 'banks', 'beneficiaries'],
);
chat.components.schemas.DemoCatalog = demoCatalog;
chat.paths['/sami/v1/demo/catalog'] = {
  get: {
    operationId: 'getDemoCatalog',
    description:
      'Read-only fixture directory for the authenticated fake owner. Only available in local/demo profiles. Does not open a chat.',
    responses: {
      200: {
        description: 'Selected demo dataset; Cache-Control: no-store',
        content: jsonContent({ $ref: '#/components/schemas/DemoCatalog' }),
      },
      ...errors,
    },
  },
};

chat.info.description =
  'ChatPay demo: text/image via Azure AI, or form edits, to transfer/topup review drafts. No local QR decoder or fallback. Bearer demo-alice, demo-bob, demo-empty or demo-duplicate in local/demo profiles. Retry keeps client_msg_id and identical payload; changed payload returns 409. No real transfer or MFA.';
chat.servers = [{ url: '/', description: 'Current Chat Service origin' }];
const operationDocs = {
  openChat: [
    'Chats',
    'Open a new chat session',
    'Returns the greeting and upload limits. Each popup opening creates a new session.',
  ],
  closeChat: [
    'Chats',
    'Close a chat session',
    'Closes the owned session. A closed session cannot accept new messages.',
  ],
  sendMessage: [
    'Messages',
    'Send text, image or draft action',
    'Synchronous turn. Reuse client_msg_id and exactly the same payload when retrying. Supports edit-only ACTION using draft_id/version. Response is chat_id and messages in USER/SAMI order; each SAMI message has the current draft snapshot or null. Ends at a reviewable draft.',
  ],
  getHistory: [
    'Messages',
    'Read earlier messages using a cursor',
    'Same-session history, oldest-to-newest in each page. Use next_cursor as before; limit is 1-100.',
  ],
  getDemoCatalog: [
    'Demo',
    'Read banks and saved beneficiaries',
    'Profile-scoped fixture directory; does not open a chat or call AI. Cache-Control: no-store.',
  ],
};
for (const path of Object.values(chat.paths)) {
  for (const operation of Object.values(path)) {
    const description = operationDocs[operation.operationId];
    if (!description) continue;
    operation.tags = [description[0]];
    operation.summary = description[1];
    operation.description = description[2];
  }
}
chat.paths['/sami/v1/chats/{chatId}/messages'].post.requestBody.content[
  'application/json'
].examples = {
  transfer: {
    summary: 'Create a draft for a saved beneficiary',
    value: {
      client_msg_id: 'swagger-transfer-1',
      type: 'TEXT',
      text: 'Chuyển mẹ tiền chợ',
      language: 'vi',
    },
  },
  topup: {
    summary: 'Prepare a mobile topup review',
    value: {
      client_msg_id: 'swagger-topup-1',
      type: 'TEXT',
      text: 'Nạp 50k cho số 0981234567',
      language: 'vi',
    },
  },
  amount: {
    summary: 'Fill the amount in the same chat',
    value: { client_msg_id: 'swagger-amount-1', type: 'TEXT', text: '500k', language: 'vi' },
  },
  edit: {
    summary: 'Use draft_id/version from the latest response',
    value: {
      client_msg_id: 'swagger-edit-1',
      type: 'ACTION',
      action: {
        type: 'EDIT_DRAFT',
        draft_id: 'replace-with-current-draft-id',
        version: 1,
        changes: { amount: 600000 },
      },
    },
  },
};

await mkdir(`${root}/contracts/fixtures/understand`, { recursive: true });
await writeFile(`${root}/contracts/ai-service.openapi.json`, JSON.stringify(ai, null, 2) + '\n');
await writeFile(
  `${root}/contracts/chat-service.openapi.json`,
  JSON.stringify(chat, null, 2) + '\n',
);
const fixture = (name, request, response) =>
  writeFile(
    `${root}/contracts/fixtures/understand/${name}.json`,
    JSON.stringify({ request, response }, null, 2) + '\n',
  );
const req = (text) => ({
  schema_version: 1,
  request_id: 'req-fixture',
  turn_id: 'turn-fixture',
  language: 'vi',
  intents_enabled: ['transfer.domestic', 'mobile.topup', 'unknown'],
  message: { text, image: null },
});
const res = (intent, relation, change_type, fields = {}) => ({
  schema_version: 1,
  request_id: 'req-fixture',
  intent,
  relation,
  change_type,
  language: 'vi',
  fields,
  safety: { prompt_attack: false },
  meta: { prompt_version: 'understand.demo.v2' },
  image: null,
});
await fixture(
  'new-transfer',
  req('Chuyển mẹ tiền chợ'),
  res('transfer.domestic', 'new', 'fill', {
    reference: [{ value: 'tiền chợ', evidence: 'tiền chợ', from: 'text' }],
  }),
);
await fixture(
  'continue-500k',
  {
    ...req('500k'),
    task_state: {
      task_type: 'transfer.domestic',
      draft_version: 1,
      status: 'PENDING_INPUT',
      phase: 'NEED_INFORMATION',
      missing: ['amount'],
      last_question: { asked_fields: ['amount'], text: 'Bạn muốn chuyển bao nhiêu?', options: [] },
    },
  },
  res('transfer.domestic', 'continue', 'fill', {
    amount: [{ value: 500000, evidence: '500k', from: 'text' }],
  }),
);
await fixture('unknown', req('Thời tiết hôm nay?'), res('unknown', 'other', 'none'));
await fixture('http-error', req('mock:http-error'), {
  http_status: 503,
  error: {
    code: 'AI_UNAVAILABLE',
    message: 'Lỗi HTTP theo fixture demo.',
    retryable: true,
    request_id: 'req-fixture',
  },
});
await fixture('timeout', req('mock:timeout'), {
  http_status: 504,
  error: {
    code: 'AI_TIMEOUT',
    message: 'Hết thời gian theo fixture demo.',
    retryable: true,
    request_id: 'req-fixture',
  },
});
const active = {
  task_type: 'transfer.domestic',
  draft_version: 1,
  status: 'PENDING_INPUT',
  phase: 'NEED_INFORMATION',
  missing: ['amount'],
  last_question: { asked_fields: ['amount'], text: 'Bạn muốn chuyển bao nhiêu?', options: [] },
};
await fixture(
  'first-500k',
  req('500k'),
  res('transfer.domestic', 'new', 'fill', {
    amount: [{ value: 500000, evidence: '500k', from: 'text' }],
  }),
);
await fixture(
  'new-transfer-1tr2',
  req('Chuyển mẹ 1tr2 tiền chợ'),
  res('transfer.domestic', 'new', 'fill', {
    amount: [{ value: 1200000, evidence: '1tr2', from: 'text' }],
    reference: [{ value: 'tiền chợ', evidence: 'tiền chợ', from: 'text' }],
  }),
);
await fixture(
  'correction',
  { ...req('sửa số tiền thành 600k'), task_state: active },
  res('transfer.domestic', 'continue', 'correction', {
    amount: [{ value: 600000, evidence: '600k', from: 'text' }],
  }),
);
await fixture(
  'new-recipient',
  { ...req('đổi người nhận sang MB STK 0000123456'), task_state: active },
  res('transfer.domestic', 'continue', 'new_recipient', {
    bank: [{ value: 'MB', evidence: 'MB', from: 'text' }],
    account_no: [{ value: '0000123456', evidence: '0000123456', from: 'text' }],
  }),
);
await fixture(
  'cancel',
  { ...req('thôi không chuyển nữa'), task_state: active },
  res('transfer.domestic', 'continue', 'cancel'),
);
await fixture(
  'none',
  { ...req('ok'), task_state: active },
  res('transfer.domestic', 'continue', 'none'),
);
await fixture(
  'unrelated-active',
  { ...req('thời tiết hôm nay thế nào'), task_state: active },
  res('unknown', 'other', 'none'),
);
const topupRequest = (text, task_state) => ({
  ...req(text),
  intents_enabled: ['transfer.domestic', 'mobile.topup', 'unknown'],
  ...(task_state ? { task_state } : {}),
});
const topupState = {
  ...active,
  task_type: 'mobile.topup',
  fields: { phone_number: { state: 'filled' } },
  last_question: { asked_fields: ['amount'], text: 'Bạn muốn nạp mệnh giá nào?', options: [] },
};
await fixture(
  'topup-new',
  topupRequest('Nạp 50k cho số 0981234567'),
  res('mobile.topup', 'new', 'fill', {
    phone_number: [{ value: '0981234567', evidence: 'Nạp 50k cho số 0981234567', from: 'text' }],
    amount: [{ value: 50000, evidence: 'Nạp 50k cho số 0981234567', from: 'text' }],
  }),
);
await fixture(
  'topup-fill',
  topupRequest('50k', topupState),
  res('mobile.topup', 'continue', 'fill', {
    amount: [{ value: 50000, evidence: '50k', from: 'text' }],
  }),
);
await fixture(
  'topup-correction',
  topupRequest('Đổi sang 0912345678', topupState),
  res('mobile.topup', 'continue', 'correction', {
    phone_number: [{ value: '0912345678', evidence: '0912345678', from: 'text' }],
  }),
);
await fixture(
  'topup-cancel',
  topupRequest('Hủy nạp tiền', topupState),
  res('mobile.topup', 'continue', 'cancel'),
);
for (const [name, filename, amount] of [
  ['image-qr-amount', 'vietqr-amount.png', 500000],
  ['image-qr-no-amount', 'vietqr-no-amount.png', null],
]) {
  const request = req('');
  request.message.image = {
    image_id: 'image-fixture', media_type: 'image/png',
    data_base64: (await readFile(`${root}/contracts/fixtures/vietqr/${filename}`)).toString('base64'),
  };
  const response = res('transfer.domestic', 'new', 'fill');
  response.image = {
    status: 'OK', image_id: 'image-fixture', description: 'Azure decoded the QR image.',
    qr_status: 'qr_decoded',
    qr_transfer: {
      bank_bin: '970436', account_no: '0123456789', amount,
      reference: 'TIEN CHO', bank_code_hint: null,
    },
  };
  await fixture(name, request, response);
}
const printed = req('');
printed.message.image = {
  image_id: 'image-fixture', media_type: 'image/png',
  data_base64: (await readFile(`${root}/contracts/fixtures/images/transfer-details.png`)).toString('base64'),
};
const printedResponse = res('transfer.domestic', 'new', 'fill', {
  bank: [{ value: 'VCB', evidence: 'VCB', from: 'image' }],
  account_no: [{ value: '0123456789', evidence: 'STK 0123456789', from: 'image' }],
  amount: [{ value: 500000, evidence: '500k', from: 'image' }],
});
printedResponse.image = {
  status: 'OK', image_id: 'image-fixture',
  description: 'DEMO TRANSFER DETAILS\nVCB\nSTK 0123456789\n500k',
  qr_status: 'no_qr', qr_transfer: null,
};
await fixture('image-printed-transfer', printed, printedResponse);
const topupImage = req('');
topupImage.message.image = {
  image_id: 'image-fixture', media_type: 'image/png',
  data_base64: (await readFile(`${root}/contracts/fixtures/vietqr/topup-details.png`)).toString('base64'),
};
const topupImageResponse = res('mobile.topup', 'new', 'fill', {
  phone_number: [{ value: '0981234567', evidence: 'So dien thoai: 0981234567', from: 'image' }],
  amount: [{ value: 50000, evidence: 'Menh gia: 50.000 VND', from: 'image' }],
});
topupImageResponse.image = {
  status: 'OK', image_id: 'image-fixture',
  description: 'NAP DIEN THOAI\nSo dien thoai: 0981234567\nMenh gia: 50.000 VND',
  qr_status: 'no_qr', qr_transfer: null,
};
await fixture('image-printed-topup', topupImage, topupImageResponse);
console.log('Generated local Chat/AI OpenAPI contracts and twenty AI test fixtures.');
