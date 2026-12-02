import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const root = new URL('../sacompay-chat-service/src/main/resources/fixtures/sacompay/', import.meta.url);
const prefix = '/mock/banking/v1';
const owners = new Set(['demo-alice', 'demo-bob', 'demo-empty', 'demo-duplicate']);
const normalize = (value) =>
  value
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replaceAll('đ', 'd')
    .trim()
    .replace(/^ngan hang\s+/, '');
const send = (response, status, data) => {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  response.end(JSON.stringify(data));
};
const fail = (response, status, code, message) =>
  send(response, status, { error: { code, message } });

export async function createBankingMock({
  key = process.env.BANKING_MOCK_KEY || 'demo-banking-key',
} = {}) {
  const load = async (name) =>
    JSON.parse(await readFile(new URL(name + '.json', root), 'utf8')).data;
  const [rawBanks, rawBeneficiaries, rawAccounts] = await Promise.all([
    load('banks'),
    load('beneficiaries'),
    load('name-inquiry'),
  ]);
  const topupSettings = JSON.parse(await readFile(new URL('../topup-settings.json', root), 'utf8'));
  const banks = rawBanks.map((bank) => ({
    code: bank.bankNapasCode,
    provider_code: bank.bankCode,
    name: bank.name,
    description: bank.hintName,
    supported: bank.isInternalBank || bank.supportedTransferTypes.includes('NAPAS'),
    aliases: [
      ...new Set(
        ['bankCode', 'bankNapasCode', 'name', 'bankLegalName', 'hintName', 'hintNameEn']
          .map((field) => bank[field])
          .filter(Boolean)
          .map(normalize)
          .concat(bank.bankCode === 'MBB' ? ['mbbank', 'mb bank'] : []),
      ),
    ],
  }));
  const bankFor = (value) =>
    typeof value === 'string' && banks.find((bank) => bank.aliases.includes(normalize(value)));
  const beneficiaries = rawBeneficiaries
    .filter(
      (item) =>
        item.isSaved &&
        item.creditorDestinationType === 'A' &&
        item.destinationOrganization === 'D',
    )
    .map((item) => ({
      id: item.beneficiaryId,
      display_name: item.displayName,
      name: item.name,
      bank_code: bankFor(item.providerCode).code,
      bank_name: bankFor(item.providerCode).name,
      account_no: item.identification,
    }));
  return createServer(async (request, response) => {
    try {
      const url = new URL(request.url, 'http://banking-mock');
      if (request.method === 'GET' && url.pathname === '/healthz')
        return send(response, 200, { status: 'UP' });
      if (request.headers['x-internal-key'] !== key)
        return fail(response, 401, 'UNAUTHORIZED', 'Invalid internal key');
      if (request.method === 'GET' && url.pathname === '/setting/data-items') {
        if (
          url.searchParams.get('groupCode') !== 'FEATURE_SETTING' ||
          url.searchParams.get('parentGroupCode') !== 'GENERAL' ||
          url.searchParams.get('dataKey') !== 'TOPUP_SETTING'
        )
          return fail(response, 400, 'INVALID_SETTING', 'Unknown setting');
        return send(response, 200, topupSettings);
      }
      const path = url.pathname.slice(prefix.length);
      if (!url.pathname.startsWith(prefix + '/'))
        return fail(response, 404, 'NOT_FOUND', 'Route not found');
      if (request.method === 'GET' && path === '/banks')
        return send(response, 200, { data: banks });
      if (request.method === 'GET' && path === '/limits') {
        const owner = url.searchParams.get('customer_id');
        if (!owners.has(owner) || url.searchParams.get('service') !== 'mobile.topup')
          return fail(response, 400, 'INVALID_SERVICE', 'Unknown customer or service');
        return send(response, 200, {
          data: {
            service: 'mobile.topup',
            per_transaction_limit: 500000,
            daily_limit: 1000000,
            daily_used: owner === 'demo-bob' ? 980000 : 0,
          },
        });
      }
      if (request.method === 'GET' && ['/accounts', '/beneficiaries'].includes(path)) {
        const owner = url.searchParams.get('customer_id');
        if (!owners.has(owner))
          return fail(response, 400, 'INVALID_CUSTOMER', 'Unknown demo customer');
        if (path === '/accounts')
          return send(response, 200, {
            data: [
              {
                ref: 'source-demo',
                account_no: '0000006789',
                display: 'SacomPay •• 6789',
                currency: 'VND',
                balance: 20000000,
                available_balance: 20000000,
              },
              {
                ref: 'source-reserve',
                account_no: '0000004321',
                display: 'SacomPay •• 4321',
                currency: 'VND',
                balance: 200000000,
                available_balance: 200000000,
              },
            ],
          });
        const data = owner === 'demo-empty' ? [] : [...beneficiaries];
        if (owner === 'demo-duplicate')
          data.push({ ...beneficiaries[0], id: 'duplicate-mother', display_name: 'Mẹ' });
        return send(response, 200, { data });
      }
      if (request.method === 'POST' && path === '/name-inquiry') {
        const chunks = [];
        let size = 0;
        for await (const chunk of request) {
          size += chunk.length;
          if (size > 16384) return fail(response, 413, 'BODY_TOO_LARGE', 'Request body too large');
          chunks.push(chunk);
        }
        let body;
        try {
          body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        } catch {
          return fail(response, 400, 'INVALID_JSON', 'Invalid JSON body');
        }
        if (
          body === null ||
          typeof body !== 'object' ||
          typeof body.bank_code !== 'string' ||
          typeof body.account_no !== 'string' ||
          !/^(?=.*[0-9])[A-Za-z0-9]{1,34}$/.test(body.account_no)
        )
          return fail(response, 400, 'INVALID_ACCOUNT', 'Bank and account number must be strings');
        const bank = bankFor(body.bank_code);
        if (!bank?.supported) return fail(response, 422, 'UNSUPPORTED_BANK', 'Bank is unsupported');
        const account = rawAccounts.find(
          (item) =>
            item.providerCode === bank.provider_code && item.identification === body.account_no,
        );
        if (!account)
          return fail(response, 404, 'ACCOUNT_NOT_FOUND', 'Account not found for this bank');
        return send(response, 200, {
          data: {
            bank_code: bank.code,
            account_no: body.account_no,
            name: account.displayName,
            scenario: account.scenario,
          },
        });
      }
      return fail(response, 404, 'NOT_FOUND', 'Route not found');
    } catch {
      if (!response.headersSent) fail(response, 500, 'MOCK_ERROR', 'Banking mock failed');
      else response.end();
    }
  });
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const server = await createBankingMock();
  server.listen(
    Number(process.env.BANKING_MOCK_PORT || 8092),
    process.env.BANKING_MOCK_HOST || '127.0.0.1',
    () => console.log('Banking mock ready'),
  );
}
