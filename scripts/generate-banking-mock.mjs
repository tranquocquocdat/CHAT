import { writeFile } from 'node:fs/promises';

const prefix = '/mock/banking/v1';
const string = { type: 'string' };
const object = (properties, required = Object.keys(properties)) => ({
  type: 'object',
  properties,
  required,
});
const schemas = {
  Account: object({
    ref: string,
    account_no: string,
    display: string,
    currency: string,
    balance: { type: 'integer' },
    available_balance: { type: 'integer' },
  }),
  Beneficiary: object({
    id: string,
    display_name: string,
    name: string,
    bank_code: string,
    bank_name: string,
    account_no: string,
  }),
  Bank: object({
    code: string,
    provider_code: string,
    name: string,
    description: string,
    supported: { type: 'boolean' },
    aliases: { type: 'array', items: string },
  }),
  NameInquiry: object({ bank_code: string, account_no: string, name: string, scenario: string }),
  Error: object({ error: object({ code: string, message: string }) }),
};
const ref = (name) => ({ $ref: '#/components/schemas/' + name });
const response = (schema) => ({
  description: 'Mock response',
  content: { 'application/json': { schema } },
});
const listResponse = (name) => response(object({ data: { type: 'array', items: ref(name) } }));
const error = response(ref('Error'));
const customer = {
  name: 'customer_id',
  in: 'query',
  required: true,
  schema: { type: 'string', enum: ['demo-alice', 'demo-bob', 'demo-empty', 'demo-duplicate'] },
};
const get = (name, summary, parameters = []) => ({
  summary,
  parameters,
  responses: { 200: listResponse(name), 400: error, 401: error },
});
const spec = {
  openapi: '3.1.0',
  info: { title: 'SacomPay banking HTTP mock', version: '1.0.0' },
  servers: [{ url: 'http://127.0.0.1:8092' }],
  security: [{ internalKey: [] }],
  paths: {
    [prefix + '/accounts']: {
      get: get('Account', 'Source accounts and available balances', [customer]),
    },
    [prefix + '/beneficiaries']: {
      get: get('Beneficiary', 'Saved recipients for a demo profile', [customer]),
    },
    [prefix + '/banks']: { get: get('Bank', 'Bank directory, BINs, aliases and supported status') },
    [prefix + '/name-inquiry']: {
      post: {
        summary: 'Official account name for bank/account pair',
        requestBody: {
          required: true,
          content: {
            'application/json': { schema: object({ bank_code: string, account_no: string }) },
          },
        },
        responses: {
          200: response(object({ data: ref('NameInquiry') })),
          400: error,
          401: error,
          404: error,
          422: error,
        },
      },
    },
  },
  components: {
    securitySchemes: { internalKey: { type: 'apiKey', in: 'header', name: 'X-Internal-Key' } },
    schemas,
  },
};
schemas.TopupLimits = object({
  service: { const: 'mobile.topup' },
  per_transaction_limit: { type: 'integer', minimum: 0 },
  daily_limit: { type: 'integer', minimum: 0 },
  daily_used: { type: 'integer', minimum: 0 },
});
schemas.TopupSetting = object({
  dataKey: { const: 'TOPUP_SETTING' },
  status: string,
  isDeleted: { type: 'boolean' },
  additionalData: object({
    TOPUP_PHONE_PACKAGE: string,
    TOPUP_PHONE_PACKAGE_DEFAULT: string,
    TOPUP_PHONE_FEE: string,
  }),
});
spec.paths['/setting/data-items'] = {
  get: {
    summary: 'Topup denomination configuration',
    parameters: [
      { name: 'groupCode', in: 'query', required: true, schema: { const: 'FEATURE_SETTING' } },
      { name: 'parentGroupCode', in: 'query', required: true, schema: { const: 'GENERAL' } },
      { name: 'dataKey', in: 'query', required: true, schema: { const: 'TOPUP_SETTING' } },
    ],
    responses: { 200: listResponse('TopupSetting'), 400: error, 401: error },
  },
};
spec.paths[prefix + '/limits'] = {
  get: {
    summary: 'Read-only topup limits',
    parameters: [
      customer,
      { name: 'service', in: 'query', required: true, schema: { const: 'mobile.topup' } },
    ],
    responses: { 200: response(object({ data: ref('TopupLimits') })), 400: error, 401: error },
  },
};
await writeFile(
  new URL('../contracts/banking-mock.openapi.json', import.meta.url),
  JSON.stringify(spec, null, 2) + '\n',
);

const item = (name, method, path, body, status, checks = []) => ({
  name,
  request: {
    method,
    header: [
      { key: 'X-Internal-Key', value: '{{bankingKey}}' },
      { key: 'Content-Type', value: 'application/json' },
    ],
    url: '{{bankingUrl}}' + prefix + path,
    ...(body
      ? {
          body: {
            mode: 'raw',
            raw: JSON.stringify(body, null, 2),
            options: { raw: { language: 'json' } },
          },
        }
      : {}),
  },
  event: [
    {
      listen: 'test',
      script: {
        type: 'text/javascript',
        exec: [
          `pm.test('HTTP ${status}', () => pm.response.to.have.status(${status}));`,
          ...checks,
        ],
      },
    },
  ],
});
const collection = {
  info: {
    name: 'SAMI - Banking mock APIs',
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
    description:
      'Account, Beneficiary, Bank Directory and Name Inquiry. Mock data only; AI stays separate.',
  },
  variable: [
    { key: 'bankingUrl', value: 'http://127.0.0.1:8092' },
    { key: 'bankingKey', value: 'demo-banking-key' },
  ],
  item: [
    item(
      '01 - Source accounts and balances',
      'GET',
      '/accounts?customer_id=demo-alice',
      null,
      200,
      [
        "pm.test('Available balance', () => pm.expect(pm.response.json().data[0].available_balance).to.eql(20000000));",
      ],
    ),
    item('02 - Saved beneficiaries', 'GET', '/beneficiaries?customer_id=demo-alice', null, 200, [
      "pm.test('Mother exists', () => pm.expect(pm.response.json().data.some(x => x.display_name === 'Mẹ')).to.eql(true));",
    ]),
    item('03 - Bank directory', 'GET', '/banks', null, 200, [
      "pm.test('22 supported banks', () => pm.expect(pm.response.json().data.filter(x => x.supported).length).to.eql(22));",
    ]),
    item(
      '04 - Official account name',
      'POST',
      '/name-inquiry',
      { bank_code: '970436', account_no: '0123456789' },
      200,
      [
        "pm.test('Name and leading zero', () => {const x=pm.response.json().data;pm.expect(x.name).to.eql('NGUYEN VAN CUONG');pm.expect(x.account_no).to.eql('0123456789');});",
      ],
    ),
    item(
      '05 - Wrong bank has no match',
      'POST',
      '/name-inquiry',
      { bank_code: '970407', account_no: '0123456789' },
      404,
    ),
    item(
      '06 - Empty beneficiary profile',
      'GET',
      '/beneficiaries?customer_id=demo-empty',
      null,
      200,
      ["pm.test('Empty list', () => pm.expect(pm.response.json().data).to.eql([]));"],
    ),
    item(
      '07 - Duplicate mother profile',
      'GET',
      '/beneficiaries?customer_id=demo-duplicate',
      null,
      200,
      [
        "pm.test('Two mothers', () => pm.expect(pm.response.json().data.filter(x => x.display_name === 'Mẹ').length).to.eql(2));",
      ],
    ),
  ],
};
collection.item.push(
  item('08 - Topup denomination settings', 'GET', '/banks', null, 200, [
    "pm.test('Includes 100k',()=>pm.expect(pm.response.json().data[0].additionalData.TOPUP_PHONE_PACKAGE.split('|')).to.include('100000'));",
  ]),
);
collection.item.at(-1).request.url =
  '{{bankingUrl}}/setting/data-items?groupCode=FEATURE_SETTING&parentGroupCode=GENERAL&dataKey=TOPUP_SETTING';
collection.item.push(
  item(
    '09 - Topup daily limits',
    'GET',
    '/limits?customer_id=demo-bob&service=mobile.topup',
    null,
    200,
    [
      "pm.test('Remaining 20k',()=>{const x=pm.response.json().data;pm.expect(x.daily_limit-x.daily_used).to.eql(20000);});",
    ],
  ),
);
await writeFile(
  new URL('../postman/SAMI-Banking-Mock.postman_collection.json', import.meta.url),
  JSON.stringify(collection, null, 2) + '\n',
);
console.log('Generated banking mock OpenAPI and Postman collection.');
