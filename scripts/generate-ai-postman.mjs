import { mkdir, readFile, writeFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const output = new URL('postman/', root);
const stringify = (value) => JSON.stringify(value, null, 2) + '\n';
const event = (listen, script) => ({
  listen,
  script: { type: 'text/javascript', exec: script.trim().split('\n') },
});
const schema = 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json';
const baseUrl = 'https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io';
const requestId = '{{samiAiRequestId}}';
const turnId = '{{samiAiTurnId}}';
const ok = `pm.test('HTTP 200', () => pm.response.to.have.status(200));
const data = pm.response.json();`;
const meta = `pm.test('Có prompt version', () => pm.expect(data.meta.prompt_version).to.be.a('string').and.not.empty);`;

function request(name, path, body, description, tests) {
  return {
    name,
    request: {
      method: body === undefined ? 'GET' : 'POST',
      auth: { type: 'noauth' },
      header:
        body === undefined
          ? []
          : [
              { key: 'Content-Type', value: 'application/json' },
              { key: 'X-Internal-Key', value: '{{samiAiInternalKey}}' },
              { key: 'X-Request-Id', value: requestId },
            ],
      url: {
        raw: `{{samiAiBaseUrl}}${path}`,
        host: ['{{samiAiBaseUrl}}'],
        path: path.slice(1).split('/'),
      },
      description,
      ...(body === undefined
        ? {}
        : {
            body: {
              mode: 'raw',
              raw: JSON.stringify(body, null, 2),
              options: { raw: { language: 'json' } },
            },
          }),
    },
    event: [event('test', `(() => {\n${tests}\n})();`)],
    response: [],
  };
}

const understand = (text, task_state = null) => ({
  schema_version: 1,
  request_id: requestId,
  turn_id: turnId,
  language: 'vi',
  intents_enabled: ['transfer.domestic', 'mobile.topup', 'unknown'],
  message: { text, image: null },
  task_state,
  history: { summary: '', turns: [] },
});
const understandTests = (intent, extra = '') => `${ok}
pm.test('Request ID và schema', () => { pm.expect(data.request_id).to.eql(pm.variables.get('samiAiRequestId')); pm.expect(data.schema_version).to.eql(1); });
pm.test('Intent ${intent}', () => pm.expect(data.intent).to.eql('${intent}'));
${meta}
${extra}`;
async function understandImage(path) {
  const payload = understand('');
  payload.message.image = {
    image_id: '{{samiAiImageId}}',
    media_type: 'image/png',
    data_base64: (await readFile(new URL(path, root))).toString('base64'),
  };
  return payload;
}
const passage = {
  passage_id: 'demo:topup-fee',
  title: 'Dữ liệu nạp điện thoại giả lập',
  heading: 'Phí demo',
  text: 'Trong bộ dữ liệu demo phục vụ kiểm thử, phí nạp điện thoại là 0 đồng. Đây không phải biểu phí thực tế của ngân hàng.',
};
const answer = (question) => ({
  schema_version: 1,
  request_id: requestId,
  turn_id: turnId,
  language: 'vi',
  question,
  passages: [passage],
  history: [],
});
const turns = [
  { role: 'user', text: 'Tôi muốn nạp 50k cho số điện thoại demo.' },
  {
    role: 'assistant',
    text: 'Phiếu nạp demo có mệnh giá 50000 đồng, đang chờ khách kiểm tra; chưa thực hiện giao dịch.',
  },
  { role: 'user', text: 'Tôi cần nhân viên hỗ trợ thêm.' },
];
const summarize = (purpose) => ({ request_id: requestId, purpose, turns, previous_summary: null });
const summaryTests = `${ok}
pm.test('Có summary', () => pm.expect(data.summary).to.be.a('string').and.not.empty);
${meta}`;

const collection = {
  info: {
    _postman_id: '2b73ab0b-d620-4c6c-9144-67ba948f8ca5',
    name: 'SAMI AI Service - Azure (direct)',
    schema,
    description:
      'Gọi trực tiếp AI service Azure, không cần BE Java/UI. Import postman/SAMI-AI-Azure.postman_environment.json và chọn SAMI AI Azure - Ready (có key). Chạy từ 01 đến 12; mỗi lần Send sinh request_id/turn_id mới. Ảnh gốc gửi trực tiếp, không có dữ liệu QR giải mã cục bộ. Dữ liệu là fixture kiểm thử. Xem postman/AI-AZURE.md.',
  },
  variable: [{ key: 'samiAiBaseUrl', value: baseUrl, type: 'string' }],
  event: [
    event(
      'prerequest',
      `
pm.variables.set('samiAiRequestId', pm.variables.replaceIn('{{$guid}}'));
pm.variables.set('samiAiTurnId', pm.variables.replaceIn('{{$guid}}'));
pm.variables.set('samiAiImageId', pm.variables.replaceIn('{{$guid}}'));
if (pm.request.method !== 'GET' && !String(pm.variables.get('samiAiInternalKey') || '').trim()) {
  throw new Error('Import postman/SAMI-AI-Azure.postman_environment.json và chọn SAMI AI Azure - Ready. Không chọn environment TEMPLATE hoặc bản key trống cũ.');
}`,
    ),
  ],
  item: [
    request(
      '01 - Health',
      '/healthz',
      undefined,
      'Không cần key; kiểm tra AI service hoạt động.',
      "pm.test('HTTP 200', () => pm.response.to.have.status(200));",
    ),
    request(
      '02 - Understand: chuyển tiền mới',
      '/internal/ai/v1/understand',
      understand('Chuyển mẹ 500k tiền chợ'),
      'AI trích xuất; không tra danh bạ, không lập phiếu hoặc chuyển tiền.',
      understandTests(
        'transfer.domestic',
        "pm.test('Trích xuất 500k có bằng chứng', () => pm.expect(data.fields.amount.some(c => c.value === 500000 && c.from === 'text' && c.evidence.includes('500k'))).to.eql(true));",
      ),
    ),
    request(
      '03 - Understand: bổ sung 500k vào phiếu',
      '/internal/ai/v1/understand',
      understand('500k', {
        task_type: 'transfer.domestic',
        draft_version: 1,
        status: 'PENDING_INPUT',
        phase: 'NEED_INFORMATION',
        fields: { amount: { state: 'missing' } },
        missing: ['amount'],
        last_question: {
          asked_fields: ['amount'],
          text: 'Bạn muốn chuyển bao nhiêu?',
          options: [],
        },
      }),
      'task_state giả lập do Chat cung cấp; AI không giữ phiên từ request trước.',
      understandTests(
        'transfer.domestic',
        "pm.test('Bổ sung cùng task', () => { pm.expect(data.relation).to.eql('continue'); pm.expect(data.change_type).to.eql('fill'); pm.expect(data.fields.amount.some(c => c.value === 500000)).to.eql(true); });",
      ),
    ),
    request(
      '04 - Understand: nạp điện thoại',
      '/internal/ai/v1/understand',
      understand('Nạp 50k cho số 0981234567'),
      'Trích xuất SĐT và mệnh giá; nhà mạng/phí/hạn mức vẫn do Chat kiểm tra.',
      understandTests(
        'mobile.topup',
        "pm.test('SĐT và mệnh giá', () => { pm.expect(data.fields.phone_number.some(c => c.value === '0981234567')).to.eql(true); pm.expect(data.fields.amount.some(c => c.value === 50000)).to.eql(true); });",
      ),
    ),
    request(
      '05 - Answer: có dữ liệu trả lời',
      '/internal/ai/v1/answer',
      answer('Phí nạp điện thoại trong bộ dữ liệu demo là bao nhiêu?'),
      'Chỉ dùng passage giả lập có phí 0 đồng; không phải chính sách ngân hàng thực tế.',
      `${ok}
pm.test('Có câu trả lời dựa trên dữ liệu', () => { pm.expect(data.grounded).to.eql(true); pm.expect(data.answer).to.be.a('string').and.not.empty; pm.expect(data.used_passage_ids).to.be.an('array').and.not.empty; });
pm.test('Không trích nguồn lạ', () => pm.expect(data.used_passage_ids.every(id => id === 'demo:topup-fee')).to.eql(true));
${meta}`,
    ),
    request(
      '06 - Answer: không đủ dữ liệu',
      '/internal/ai/v1/answer',
      answer('Tỷ giá EUR sang JPY hôm nay là bao nhiêu?'),
      'Passage chỉ có phí nạp demo; phải báo không đủ dữ liệu, không tự tìm kiếm.',
      `${ok}
pm.test('Không tự tạo câu trả lời', () => { pm.expect(data.grounded).to.eql(false); pm.expect(data.answer).to.eql(''); pm.expect(data.used_passage_ids).to.deep.eql([]); });
${meta}`,
    ),
    request(
      '07 - Summarize: lịch sử',
      '/internal/ai/v1/summarize',
      summarize('history'),
      'Tóm tắt lượt chat để Chat có thể lưu vào history.summary; chưa thực hiện giao dịch.',
      summaryTests,
    ),
    request(
      '08 - Summarize: bàn giao',
      '/internal/ai/v1/summarize',
      summarize('handoff'),
      'Chỉ tạo nội dung tóm tắt; không gửi thông tin cho nhân viên hay tạo handoff thực tế.',
      summaryTests,
    ),
    request(
      '09 - Understand: ảnh VietQR có số tiền',
      '/internal/ai/v1/understand',
      await understandImage('contracts/fixtures/vietqr/vietqr-amount.png'),
      'Azure nhận ảnh gốc và tự giải mã QR. Request image chỉ có image_id/media_type/data_base64. fields có thể rỗng; kết quả QR nằm trong image.qr_transfer.',
      understandTests('transfer.domestic', `pm.test('Azure QR result', () => {
  pm.expect(data.image.status).to.eql('OK');
  pm.expect(data.image.qr_status).to.eql('qr_decoded');
  pm.expect(data.image.qr_transfer.account_no).to.eql('0123456789');
  pm.expect(data.image.qr_transfer.amount).to.eql(500000);
});`),
    ),
    request(
      '10 - Understand: ảnh VietQR thiếu số tiền',
      '/internal/ai/v1/understand',
      await understandImage('contracts/fixtures/vietqr/vietqr-no-amount.png'),
      'Azure tự đọc QR; số tiền chưa có phải giữ null. Chat có thể hỏi ở lượt sau.',
      understandTests('transfer.domestic', `pm.test('QR keeps absent amount null', () => {
  pm.expect(data.image.status).to.eql('OK');
  pm.expect(data.image.qr_status).to.eql('qr_decoded');
  pm.expect(data.image.qr_transfer.account_no).to.eql('0123456789');
  pm.expect(data.image.qr_transfer.amount).to.eql(null);
});`),
    ),
    request(
      '11 - Understand: ảnh chữ chuyển tiền',
      '/internal/ai/v1/understand',
      await understandImage('contracts/fixtures/images/transfer-details.png'),
      'Ảnh không có QR, Azure trả ứng viên from=image và nội dung ảnh để Chat kiểm chứng.',
      understandTests('transfer.domestic', `pm.test('Image candidates', () => {
  pm.expect(data.image.status).to.eql('OK');
  pm.expect(data.image.qr_transfer).to.eql(null);
  pm.expect((data.fields.account_no || []).some(c => c.value === '0123456789' && c.from === 'image')).to.eql(true);
  pm.expect((data.fields.amount || []).some(c => c.value === 500000 && c.from === 'image')).to.eql(true);
});`),
    ),
    request(
      '12 - Understand: ảnh nạp điện thoại',
      '/internal/ai/v1/understand',
      await understandImage('contracts/fixtures/vietqr/topup-details.png'),
      'Ảnh in số điện thoại và mệnh giá. Azure trả ứng viên phone_number/amount from=image; Chat kiểm chứng trước khi dựng phiếu.',
      understandTests('mobile.topup', `pm.test('Topup image candidates', () => {
  pm.expect(data.image.status).to.eql('OK');
  pm.expect((data.fields.phone_number || []).some(c => c.value === '0981234567' && c.from === 'image')).to.eql(true);
  pm.expect((data.fields.amount || []).some(c => c.value === 50000 && c.from === 'image')).to.eql(true);
});`),
    ),
  ],
};
const environment = {
  id: '795ec8c8-09fc-4a85-9a85-8849e016c994',
  name: 'SAMI AI Azure - TEMPLATE (key trống)',
  values: [
    { key: 'samiAiBaseUrl', value: baseUrl, enabled: true, type: 'default' },
    { key: 'samiAiInternalKey', value: '', enabled: true, type: 'secret' },
  ],
  _postman_variable_scope: 'environment',
};
await mkdir(output, { recursive: true });
await writeFile(new URL('SAMI-AI-Azure.postman_collection.json', output), stringify(collection));
await mkdir(new URL('templates/', output), { recursive: true });
await writeFile(
  new URL('templates/SAMI-AI-Azure.postman_environment.template.json', output),
  stringify(environment),
);
console.log(
  `Generated AI collection: ${collection.item.length} requests and blank sharing template.`,
);

let source = '';
try {
  source = await readFile(new URL('.local/ai-remote.env', root), 'utf8');
} catch (error) {
  if (error.code !== 'ENOENT') throw error;
}
const settings = Object.fromEntries(
  source
    .split(/\r?\n/)
    .map((line) => line.match(/^\s*(AI_BASE_URL|AI_INTERNAL_KEY)=(.*)$/))
    .filter(Boolean)
    .map((m) => [m[1], m[2].trim()]),
);
const key = process.env.AI_INTERNAL_KEY?.trim() || settings.AI_INTERNAL_KEY;
const readyPath = new URL('SAMI-AI-Azure.postman_environment.json', output);
if (key) {
  const local = structuredClone(environment);
  local.id = 'd4830b28-6db4-4345-9ee2-bb173fc30d82';
  local.name = 'SAMI AI Azure - Ready';
  local.values[0].value = process.env.AI_BASE_URL?.trim() || settings.AI_BASE_URL || baseUrl;
  local.values[1].value = key;
  local.values[1].type = 'default';
  await writeFile(readyPath, stringify(local));
  console.log(
    'Ready environment WITH KEY: postman/SAMI-AI-Azure.postman_environment.json (Git ignored).',
  );
} else {
  let existing;
  try {
    existing = JSON.parse(await readFile(readyPath, 'utf8'));
  } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }
  if (
    existing?.values?.some((v) => v.key === 'samiAiInternalKey' && String(v.value || '').trim())
  ) {
    console.log('No source key configured; preserved the existing ready environment and its key.');
  } else {
    console.log(
      'No key configured; no ready environment was generated. Set AI_INTERNAL_KEY or .local/ai-remote.env.',
    );
  }
}
