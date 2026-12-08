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
const valueField = value => obj({ state: en('missing', 'filled', 'error'), value, source: en('context') }, ['state']);
const task = obj({
  task_type: en('transfer.domestic', 'mobile.topup'),
  draft_version: { type: 'integer', minimum: 1 },
  status: en('PENDING_INPUT', 'PENDING_CONFIRM'),
  phase: en('NEED_INFORMATION', 'NEED_CONFIRMATION'),
  fields: obj({ bank: stateField, account_no: stateField, amount: valueField(integer), reference: valueField(str), phone_number: valueField(str) }),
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
    version: '1.2.0',
    description:
      'Local integration subset, not the upstream generated schema. Chat sends permitted amount/reference/phone values and bounded history. Original images have no locally decoded qr field. QR decoding belongs to AI.',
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


// Chat OpenAPI is generated from static/api.yaml by Maven; export with scripts/export-chat-openapi.mjs.

await mkdir(`${root}/contracts/fixtures/understand`, { recursive: true });
await writeFile(`${root}/contracts/ai-service.openapi.json`, JSON.stringify(ai, null, 2) + '\n');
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
console.log('Generated AI OpenAPI contract and twenty AI test fixtures. Chat OpenAPI source is static/api.yaml; Java is generated by Maven.');
