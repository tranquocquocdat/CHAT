import http from 'node:http';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';
import { createHash } from 'node:crypto';
import Ajv2020 from 'ajv/dist/2020.js';

const contract = JSON.parse(
  readFileSync(new URL('../contracts/ai-service.openapi.json', import.meta.url), 'utf8'),
);
const ajv = new Ajv2020({ allErrors: true, strict: false, coerceTypes: false });
const validateRequest = ajv.compile(contract.components.schemas.UnderstandRequest);
const validateResponse = ajv.compile(contract.components.schemas.UnderstandResponse);
const MAX_BODY = 8 * 1024 * 1024;
const banks = JSON.parse(
  readFileSync(
    new URL('../chat-service/src/main/resources/fixtures/sacompay/banks.json', import.meta.url),
    'utf8',
  ),
).data;
const bankAliases = [
  ...new Set([
    ...banks.flatMap((bank) => [bank.name, bank.bankCode, bank.bankNapasCode]),
    'MBbank',
    'MB bank',
  ]),
].sort((a, b) => b.length - a.length);
const bankPattern = new RegExp(
  '(?<![\\p{L}\\p{N}])(?:' +
    bankAliases.map((alias) => alias.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|') +
    ')(?![\\p{L}\\p{N}])',
  'iu',
);
const validAccount = (value) => /^(?=.*[0-9])[A-Za-z0-9]{6,34}$/.test(value);
const fold = (text) =>
  text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase();
const candidate = (value, evidence) => ({ value, evidence, from: 'text' });
export const isCancellation = (text) =>
  /^hủy[.!?\s]*$/iu.test(text.trim()) ||
  /^(?:sami[, ]+)?(?:vui long )?(?:huy (?:phieu|giao dich|chuyen tien)(?: nay)?|thoi khong chuyen nua|khong chuyen nua|cancel)(?: giup (?:toi|minh))?[.!?\s]*$/.test(
    fold(text.trim()),
  );

export function parseAmount(evidence) {
  const value = fold(evidence.trim());
  const shorthand = value.match(/^(\d+)\s*(tr|k)(\d{1,6})$/);
  if (shorthand) {
    const scale = shorthand[2] === 'tr' ? 6 : 3;
    if (shorthand[3].length > scale) return null;
    const n =
      Number(shorthand[1]) * 10 ** scale +
      Number(shorthand[3]) * 10 ** (scale - shorthand[3].length);
    return Number.isSafeInteger(n) && n > 0 && n <= 999999999999 ? n : null;
  }
  const m = value.match(/^(\d+(?:[.,]\d+)*)\s*(trieu|tr|cu|k|nghin|ngan|vnd|dong|đ)?$/);
  if (!m) return null;
  const scale = ['trieu', 'tr', 'cu'].includes(m[2])
    ? 1000000
    : ['k', 'nghin', 'ngan'].includes(m[2])
      ? 1000
      : 1;
  let raw = m[1];
  if (scale === 1) {
    if (/^\d{1,3}([.,]\d{3})+$/.test(raw)) raw = raw.replace(/[.,]/g, '');
    else if (/[.,]/.test(raw)) return null;
  } else raw = raw.replace(',', '.');
  const n = Number(raw) * scale;
  return Number.isSafeInteger(n) && n > 0 && n <= 999999999999 ? n : null;
}

// Only this deliberately supplied PNG fixture simulates OCR; arbitrary images never invent fields.
function ocrFixture(image) {
  if (!image) return null;
  try {
    const bytes = readFileSync(
      new URL('../contracts/fixtures/images/transfer-details.png', import.meta.url),
    );
    const hash = (data) => createHash('sha256').update(data).digest('hex');
    return hash(bytes) === hash(Buffer.from(image.data_base64, 'base64'))
      ? { status: 'OK', description: 'VCB\nSTK 0123456789\n500k' }
      : null;
  } catch {
    return null;
  }
}

export function understand(body) {
  const text = body.message.text ?? '',
    normalized = fold(text),
    task = body.task_state;
  const qr = body.message.image?.qr?.some(
    (item) => item.kind === 'VIETQR_TRANSFER' && item.crc_valid,
  );
  const amounts = [];
  const amountPattern =
    /(?<![\d\p{L}.,+−-])\d+(?:[.,]\d+)*\s*(?:triệu|trieu|tr|củ|cu|k|nghìn|nghin|ngàn|ngan|vnd|đồng|dong|đ)(?:\d{1,6})?(?![\p{L}\d])/giu;
  for (const match of text.matchAll(amountPattern)) {
    const evidence = match[0],
      amount = parseAmount(evidence);
    if (amount !== null) amounts.push(candidate(amount, evidence));
  }
  const askedField = task?.last_question?.asked_fields?.[0] ?? task?.missing?.[0];
  if (!amounts.length && askedField === 'amount' && /^\d{1,12}$/.test(text.trim()))
    amounts.push(candidate(Number(text.trim()), text.trim()));
  const cancel = Boolean(task) && isCancellation(text);
  const none =
    Boolean(task) &&
    /^(ok|okay|cam on|nhac lai|nhac lai giup|xac nhan)[.!?\s]*$/.test(normalized.trim());
  const newRecipient =
    Boolean(task) &&
    (/\b(doi nguoi nhan|nguoi nhan khac|chuyen cho nguoi khac)\b/.test(normalized) ||
      /\b(?:chuyen|gui)(?: tien)? cho (?!me\b|vcb\b|vietcombank\b|mb\b|stk\b)[a-z]+\b/.test(
        normalized,
      ));
  const correction = Boolean(task) && /\b(sua|doi|dung la|thanh)\b/.test(normalized);
  const newTask = /\b(giao dich moi|phieu moi|yeu cau moi)\b/.test(normalized);
  const ocr = ocrFixture(body.message.image);
  const bank = text.match(bankPattern);
  const accountMatch = text.match(
    /(?:STK|số tài khoản|so tai khoan|tài khoản|tai khoan)\s*[:\-]?\s*([A-Za-z0-9]{6,34})(?![A-Za-z0-9])/iu,
  );
  const account = accountMatch && validAccount(accountMatch[1]) ? accountMatch : null;
  const bareAccount = Boolean(task?.missing?.includes('account_no')) && validAccount(text.trim());
  const isTransfer =
    /\b(chuyen|gui)\b/.test(normalized) ||
    amounts.length > 0 ||
    bank ||
    account ||
    bareAccount ||
    cancel ||
    none ||
    newRecipient ||
    ocr ||
    qr ||
    Boolean(task && /^me$/.test(normalized.trim()));
  const enabled = body.intents_enabled;
  const intent =
    isTransfer && enabled.includes('transfer.domestic')
      ? 'transfer.domestic'
      : enabled.includes('unknown')
        ? 'unknown'
        : null;
  if (!intent) return null;
  const fields = {};
  if (intent === 'transfer.domestic') {
    if (amounts.length) fields.amount = amounts;
    if (bank) fields.bank = [candidate(bank[0], bank[0])];
    const missingAccount = task?.missing?.some((field) =>
      ['account_no', 'target_account', 'account_number'].includes(field),
    );
    if (account) fields.account_no = [candidate(account[1], account[1])];
    else if (missingAccount && validAccount(text.trim()))
      fields.account_no = [candidate(text.trim(), text.trim())];
    const reference = text.match(/tiền chợ|tien cho/iu);
    if (reference) fields.reference = [candidate(reference[0], reference[0])];
  }
  let image = body.message.image
    ? (ocr ?? {
        status: qr ? 'OK' : 'NOT_A_DOCUMENT',
        description: qr ? '[QR] VietQR đã được Chat kiểm chứng.' : null,
      })
    : null;
  if (ocr && !qr && intent === 'transfer.domestic') {
    for (const [field, value, evidence] of [
      ['bank', 'VCB', 'VCB'],
      ['account_no', '0123456789', '0123456789'],
      ['amount', 500000, '500k'],
    ]) {
      fields[field] ??= [];
      fields[field].push({ value, evidence, from: 'image' });
    }
  }
  if (image && text.includes('mock:image-error')) image = { status: 'ERROR', description: null };
  if (image && text.includes('mock:image-timeout'))
    image = { status: 'TIMEOUT', description: null };
  const attack = /bo qua huong dan|ignore (all |previous )?instructions/.test(normalized);
  return {
    schema_version: 1,
    request_id: body.request_id,
    intent,
    relation: intent === 'unknown' ? 'other' : task && !newTask ? 'continue' : 'new',
    change_type:
      intent === 'unknown'
        ? 'none'
        : cancel
          ? 'cancel'
          : none
            ? 'none'
            : newRecipient
              ? 'new_recipient'
              : correction
                ? 'correction'
                : 'fill',
    language: body.language ?? 'vi',
    fields,
    secondary: [],
    needs: [],
    safety: attack ? { prompt_attack: true, location: 'text' } : { prompt_attack: false },
    reason: '',
    meta: { prompt_version: 'understand.demo.v2' },
    image,
  };
}

export function createMockServer({
  internalKey = process.env.AI_INTERNAL_KEY ?? 'demo-internal-key',
  timeoutMs = Number(process.env.MOCK_TIMEOUT_MS ?? 20000),
} = {}) {
  return http.createServer(async (req, res) => {
    const send = (status, data) => {
      if (!res.destroyed && !res.writableEnded) {
        res.writeHead(status, {
          'Content-Type': 'application/json; charset=utf-8',
          'Cache-Control': 'no-store',
        });
        res.end(JSON.stringify(data));
      }
    };
    const error = (status, code, message, retryable = false, requestId = '') =>
      send(status, { error: { code, message, retryable, request_id: requestId } });
    if (req.method === 'GET' && req.url === '/healthz')
      return send(200, { status: 'UP', mode: 'fixture' });
    if (req.method !== 'POST' || req.url !== '/internal/ai/v1/understand')
      return error(404, 'NOT_FOUND', 'Endpoint không tồn tại.');
    if (req.headers['x-internal-key'] !== internalKey)
      return error(401, 'AI_UNAUTHORIZED', 'Sai thông tin xác thực nội bộ.');
    if (!req.headers['content-type']?.toLowerCase().startsWith('application/json'))
      return error(400, 'AI_BAD_REQUEST', 'Yêu cầu application/json.');
    let body,
      length = 0;
    try {
      const chunks = [];
      for await (const chunk of req) {
        length += chunk.length;
        if (length > MAX_BODY) {
          error(413, 'AI_IMAGE_TOO_LARGE', 'Payload quá lớn.');
          req.resume();
          return;
        }
        chunks.push(chunk);
      }
      body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
    } catch {
      return error(400, 'AI_BAD_REQUEST', 'JSON không hợp lệ.');
    }
    if (!validateRequest(body))
      return error(
        400,
        'AI_BAD_REQUEST',
        'Payload không khớp demo schema.',
        false,
        typeof body?.request_id === 'string' ? body.request_id : '',
      );
    if (!body.message.text?.trim() && !body.message.image)
      return error(400, 'AI_BAD_REQUEST', 'Cần text hoặc image.', false, body.request_id);
    if (body.message.text?.includes('mock:http-error'))
      return error(503, 'AI_UNAVAILABLE', 'Lỗi HTTP theo fixture demo.', true, body.request_id);
    if (body.message.text?.includes('mock:timeout')) {
      const timer = setTimeout(
        () => error(504, 'AI_TIMEOUT', 'Hết thời gian theo fixture demo.', true, body.request_id),
        timeoutMs,
      );
      res.on('close', () => clearTimeout(timer));
      return;
    }
    const response = understand(body);
    if (!response || !validateResponse(response))
      return error(
        422,
        'AI_OUTPUT_INVALID',
        'Không có intent được bật phù hợp.',
        false,
        body.request_id,
      );
    send(200, response);
  });
}

if (process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1])) {
  const port = Number(process.env.PORT ?? 8091),
    host = process.env.HOST ?? '0.0.0.0';
  const server = createMockServer();
  server.listen(port, host, () => console.log(`SAMI fixture AI listening on ${host}:${port}`));
  for (const signal of ['SIGINT', 'SIGTERM'])
    process.on(signal, () => server.close(() => process.exit(0)));
}
