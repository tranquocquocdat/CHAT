import { mkdir, readFile, writeFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const output = new URL('postman/', root);
const json = (value) => JSON.stringify(value, null, 2);
const lines = (script) => script.trim().split('\n');
// Isolate names such as `data` from Postman/Newman's legacy sandbox globals.
const event = (listen, script) => ({
  listen,
  script: { type: 'text/javascript', exec: lines(`(() => {\n${script}\n})();`) },
});
const status = (code) => `pm.test('HTTP ${code}', () => pm.response.to.have.status(${code}));`;
const phase = (value) =>
  `pm.test('Phase ${value}', () => pm.expect(data.phase).to.eql('${value}'));`;
const parsed = 'const data = pm.response.json();';
const saveDraft = `
const draft = (data.assistant_message.blocks || []).find(block => block.type === 'transfer_draft')?.draft;
pm.test('Có phiếu hiện hành', () => pm.expect(draft).to.be.an('object'));
if (draft) {
  pm.collectionVariables.set('draftId', draft.draft_id);
  pm.collectionVariables.set('draftVersion', draft.version);
}
`;

function request(name, method, path, description, { body, tests = '', before = '', token } = {}) {
  const raw = `{{baseUrl}}${path}`;
  const queryAt = path.indexOf('?');
  const item = {
    name,
    request: {
      method,
      header: body ? [{ key: 'Content-Type', value: 'application/json' }] : [],
      url: {
        raw,
        host: ['{{baseUrl}}'],
        path: path.slice(1, queryAt < 0 ? undefined : queryAt).split('/'),
        ...(queryAt < 0
          ? {}
          : {
              query: [...new URLSearchParams(path.slice(queryAt + 1))].map(([key, value]) => ({
                key,
                value,
              })),
            }),
      },
      description,
    },
    event: [],
    response: [],
  };
  if (token)
    item.request.auth = {
      type: 'bearer',
      bearer: [{ key: 'token', value: token, type: 'string' }],
    };
  if (body) {
    item.request.body = { mode: 'raw', raw: json(body), options: { raw: { language: 'json' } } };
    // Postman's substitution produces a JSON number, not a quoted string.
    item.request.body.raw = item.request.body.raw.replace('"{{draftVersion}}"', '{{draftVersion}}');
  }
  if (before) item.event.push(event('prerequest', before));
  if (tests) item.event.push(event('test', tests));
  return item;
}

const api = '/sami/v1';
const messages = `${api}/chats/{{chatId}}/messages`;
const turn = (suffix) => `{{runId}}-${suffix}`;
const text = (suffix, value) => ({
  client_msg_id: turn(suffix),
  type: 'TEXT',
  text: value,
  language: 'vi',
});
const action = (suffix, value) => ({
  client_msg_id: turn(suffix),
  type: 'ACTION',
  action: { draft_id: '{{draftId}}', version: '{{draftVersion}}', ...value },
});
const edit = (suffix, changes) => action(suffix, { type: 'EDIT_DRAFT', changes });

const sessionKeys = [
  'chatId',
  'draftId',
  'draftVersion',
  'optionRef',
  'cursor',
  'historyBeforeSequence',
  'firstDraftId',
  'firstVersion',
  'replayResponse',
  'fillVersion',
];
const reset = `${json(sessionKeys)}.forEach(key => pm.collectionVariables.unset(key));`;
function open(name = '01 - Mở phiên mới') {
  return request(
    name,
    'POST',
    `${api}/chats`,
    'Chạy đầu tiên trong mỗi folder. Tạo runId mới và tự lưu chatId; không mở lại phiên đã đóng.',
    {
      before: `${reset}\npm.collectionVariables.set('runId', pm.variables.replaceIn('{{$guid}}'));`,
      tests: `${status(201)}\n${parsed}
pm.test('Có chat_id và lời chào', () => {
  pm.expect(data.chat_id).to.be.a('string').and.not.empty;
  pm.expect(data.messages).to.be.an('array').and.not.empty;
});
if (pm.response.code === 201 && data.chat_id) pm.collectionVariables.set('chatId', data.chat_id);`,
    },
  );
}
function close(name) {
  return request(
    name,
    'DELETE',
    `${api}/chats/{{chatId}}`,
    'Đóng phiên của folder này; HTTP 204. Bắt đầu lại từ mở phiên nếu muốn chạy lại.',
    {
      tests: `${status(204)}\nif (pm.response.code === 204) { ${reset} }`,
    },
  );
}
const successDraft = (expectedPhase, checks = '') =>
  `${status(200)}\n${parsed}\n${phase(expectedPhase)}\n${saveDraft}\n${checks}`;
const amount = text('amount', '500k');
const main = {
  name: '01 - Luồng chính: text → bổ sung → retry → sửa → lịch sử',
  description:
    'Chạy 01→10 từ trên xuống. Tự lưu toàn bộ biến. Dữ liệu fixture SacomPay, bearer demo-alice.',
  item: [
    request(
      '01 - Xem ngân hàng và người thụ hưởng',
      'GET',
      `${api}/demo/catalog`,
      'Xem dữ liệu demo. Không mở phiên hoặc gọi AI.',
      {
        tests: `${status(200)}\n${parsed}
pm.test('Danh mục ngân hàng và người thụ hưởng', () => {
  pm.expect(data.dataset).to.eql('sacompay');
  pm.expect(data.banks).to.be.an('array').and.not.empty;
  pm.expect(data.beneficiaries).to.be.an('array').and.not.empty;
});`,
      },
    ),
    open('02 - Mở phiên chat'),
    request(
      '03 - Chuyển mẹ tiền chợ (thiếu tiền)',
      'POST',
      messages,
      'Sami tìm mẹ trong danh bạ, lookup tên chính thức và hỏi số tiền. Kỳ vọng NEED_INFO.',
      {
        body: text('transfer', 'Chuyển mẹ tiền chợ'),
        tests: successDraft(
          'NEED_INFO',
          `pm.test('Mẹ được lookup, còn thiếu tiền', () => {
  pm.expect(draft.beneficiary_name).to.eql('NGUYEN THI MAI');
  pm.expect(draft.amount).to.eql(null);
});
if (draft) {
  pm.collectionVariables.set('firstDraftId', draft.draft_id);
  pm.collectionVariables.set('firstVersion', draft.version);
}`,
        ),
      },
    ),
    request(
      '04 - Bổ sung 500k (cùng phiếu)',
      'POST',
      messages,
      'Bổ sung 500000 VND trong cùng chatId. Kỳ vọng ENOUGH_INFO; tự lưu phiếu và response dùng cho retry.',
      {
        body: amount,
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Cùng phiếu, tăng version và đủ 500000', () => {
  pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('firstDraftId'));
  pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('firstVersion')));
  pm.expect(draft.amount).to.eql(500000);
  pm.expect(draft.status).to.eql('PENDING_CONFIRM');
});
pm.collectionVariables.set('replayResponse', pm.response.text());
if (draft) pm.collectionVariables.set('fillVersion', draft.version);`,
        ),
      },
    ),
    request(
      '05 - Retry đúng request 500k',
      'POST',
      messages,
      'Giữ nguyên client_msg_id và payload bước 04. Kết quả phải giống hoàn toàn, không thêm tin/phiên bản. Không tự sinh UUID ở request retry.',
      {
        body: amount,
        tests: `${status(200)}\n${parsed}
pm.test('Replay giữ nguyên turn, message và response', () => {
  pm.expect(data).to.deep.eql(JSON.parse(pm.collectionVariables.get('replayResponse')));
});`,
      },
    ),
    request(
      '06 - Sửa số tiền thành 600000',
      'POST',
      messages,
      'ACTION EDIT_DRAFT dùng draftId/version được lưu tự động. Chat xử lý action trực tiếp.',
      {
        body: edit('edit-amount', { amount: 600000 }),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Sửa cùng phiếu và tăng version', () => {
  pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('firstDraftId'));
  pm.expect(draft.amount).to.eql(600000);
  pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('fillVersion')));
});`,
        ),
      },
    ),
    request(
      '07 - Đổi ngân hàng và STK sang Techcombank',
      'POST',
      messages,
      'Cặp fixture hợp lệ: TCB / 19036789012345. Chat tra lại tên VU THI LAN; tiền giữ 600000.',
      {
        body: edit('edit-recipient', { bank_code: 'TCB', account_no: '19036789012345' }),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Tên lookup mới, giữ số tiền', () => {
  pm.expect(draft.beneficiary_name).to.eql('VU THI LAN');
  pm.expect(draft.target_account).to.eql('19036789012345');
  pm.expect(draft.amount).to.eql(600000);
});`,
        ),
      },
    ),
    request(
      '08 - Lịch sử: trang mới nhất (limit=2)',
      'GET',
      `${messages}?limit=2`,
      'Hai tin mới nhất, items trả cũ→mới. Tự lưu next_cursor để gọi bước 09.',
      {
        tests: `${status(200)}\n${parsed}
pm.test('Hai tin và còn lịch sử', () => {
  pm.expect(data.items).to.have.lengthOf(2);
  pm.expect(data.has_more).to.eql(true);
  pm.expect(data.items[0].sequence).to.be.below(data.items[1].sequence);
});
if (data.next_cursor) pm.collectionVariables.set('cursor', data.next_cursor);
if (data.items?.length) pm.collectionVariables.set('historyBeforeSequence', data.items[0].sequence);`,
      },
    ),
    request(
      '09 - Lịch sử: trang cũ hơn theo cursor',
      'GET',
      `${messages}?limit=2&before={{cursor}}`,
      'Phải chạy bước 08 trước. Cursor thuộc đúng phiên; không dùng lại sau khi mở phiên mới.',
      {
        tests: `${status(200)}\n${parsed}
pm.test('Hai tin cũ hơn, không chồng trang trước', () => {
  pm.expect(data.items).to.have.lengthOf(2);
  pm.expect(data.items[1].sequence).to.be.below(Number(pm.collectionVariables.get('historyBeforeSequence')));
});
if (data.next_cursor) pm.collectionVariables.set('cursor', data.next_cursor);
else pm.collectionVariables.unset('cursor');`,
      },
    ),
    close('10 - Đóng phiên'),
  ],
};

const selection = {
  name: '02 - Người thụ hưởng trùng tên: chọn option',
  description:
    'Folder độc lập: mở phiên → Chuyển Anh Nam 500k → chọn option đầu tiên → đóng. optionRef lấy từ response, không dùng ID danh mục thay thế.',
  item: [
    open(),
    request(
      '02 - Chuyển Anh Nam 500k (trùng người nhận)',
      'POST',
      messages,
      'Fixture có hai người cùng biệt danh. Kỳ vọng NEED_SELECTION; tự lưu optionRef đầu tiên.',
      {
        body: text('duplicate', 'Chuyển Anh Nam 500k'),
        tests: successDraft(
          'NEED_SELECTION',
          `const options = data.assistant_message.blocks.find(block => block.type === 'option_list')?.options;
pm.test('Có hai lựa chọn', () => pm.expect(options).to.have.lengthOf(2));
if (options?.length) pm.collectionVariables.set('optionRef', options[0].ref);`,
        ),
      },
    ),
    request(
      '03 - Chọn người thụ hưởng đầu tiên',
      'POST',
      messages,
      'Dùng optionRef, draftId và draftVersion hiện hành. Kỳ vọng LE VAN NAM / ENOUGH_INFO.',
      {
        body: action('select', { type: 'SELECT_OPTION', option_ref: '{{optionRef}}' }),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Đã chọn LE VAN NAM', () => pm.expect(draft.beneficiary_name).to.eql('LE VAN NAM'));`,
        ),
      },
    ),
    close('04 - Đóng phiên'),
  ],
};

const image = (suffix, variable) => ({
  client_msg_id: turn(suffix),
  type: 'IMAGE',
  language: 'vi',
  image: { media_type: 'image/png', data_base64: `{{${variable}}}` },
});
const qr = {
  name: '03 - Ảnh VietQR và sửa sai bằng chat',
  description:
    'Folder độc lập, ảnh PNG fixture đã nhúng base64 trong collection; không cần upload file. Mở phiên → QR thiếu tiền → 500k → QR có tiền → báo sai tiền → sửa 600k → đóng.',
  item: [
    open(),
    request(
      '02 - VietQR chưa có số tiền',
      'POST',
      messages,
      'Ảnh thật vietqr-no-amount.png từ fixture repo. Chat giải mã/kiểm QR và luôn gọi AI; kỳ vọng hỏi số tiền.',
      {
        body: image('qr-empty', 'vietqrNoAmountBase64'),
        tests: successDraft(
          'NEED_INFO',
          `pm.test('QR thiếu tiền', () => pm.expect(draft.amount).to.eql(null));`,
        ),
      },
    ),
    request(
      '03 - Bổ sung 500k cho QR',
      'POST',
      messages,
      'Text ở lượt tiếp theo bổ sung vào phiếu đang mở.',
      {
        body: text('qr-fill', '500k'),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Đã bổ sung 500000', () => pm.expect(draft.amount).to.eql(500000));`,
        ),
      },
    ),
    request(
      '04 - VietQR có sẵn số tiền',
      'POST',
      messages,
      'Ảnh thật vietqr-amount.png. Chat kiểm QR, luôn gọi AI rồi lookup NGUYEN VAN CUONG.',
      {
        body: image('qr-amount', 'vietqrAmountBase64'),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('QR có tiền và tên lookup', () => {
  pm.expect(draft.amount).to.eql(500000);
  pm.expect(draft.beneficiary_name).to.eql('NGUYEN VAN CUONG');
});`,
        ),
      },
    ),
    request(
      '05 - Báo sai số tiền 500k',
      'POST',
      messages,
      'Phủ định số tiền cũ; không giữ lại 500k như giá trị mới. Kỳ vọng NEED_INFO.',
      {
        body: text('reject-amount', 'Sai số tiền 500k'),
        tests: successDraft(
          'NEED_INFO',
          `pm.test('Xóa số tiền bị phủ định', () => pm.expect(draft.amount).to.eql(null));`,
        ),
      },
    ),
    request(
      '06 - Sửa số tiền thành 600k bằng text',
      'POST',
      messages,
      'Khách nhập giá trị thay thế rõ ràng. Kỳ vọng ENOUGH_INFO / 600000.',
      {
        body: text('replace-amount', 'Sửa số tiền thành 600k'),
        tests: successDraft(
          'ENOUGH_INFO',
          `pm.test('Nhận số tiền thay thế', () => pm.expect(draft.amount).to.eql(600000));`,
        ),
      },
    ),
    close('07 - Đóng phiên'),
  ],
};

const negative = {
  name: '04 - Kiểm tra lỗi dự kiến: 409, 404, 400',
  description:
    'Folder độc lập. Các response lỗi ở đây là kết quả mong đợi, test vẫn phải PASS. Không có bước chuyển tiền thật.',
  item: [
    open(),
    request(
      '02 - Tạo phiếu đủ tiền để kiểm tra lỗi',
      'POST',
      messages,
      'Tạo lượt cố định để thử idempotency và stale action.',
      { body: text('original', 'Chuyển mẹ 500k tiền chợ'), tests: successDraft('ENOUGH_INFO') },
    ),
    request(
      '03 - Cùng client ID nhưng khác payload → 409',
      'POST',
      messages,
      'Cố ý dùng lại client_msg_id bước 02 nhưng đổi số tiền. Không cập nhật phiếu.',
      {
        body: text('original', 'Chuyển mẹ 600k tiền chợ'),
        tests: `${status(409)}\n${parsed}\npm.test('IDEMPOTENCY_CONFLICT', () => pm.expect(data.code).to.eql('IDEMPOTENCY_CONFLICT'));`,
      },
    ),
    request(
      '04 - Chủ khác đọc lịch sử → 404',
      'GET',
      `${messages}?limit=2`,
      'Cố ý dùng bearer demo-bob để đọc phiên demo-alice. Không tiết lộ phiên.',
      { token: 'demo-bob', tests: status(404) },
    ),
    request(
      '05 - Version phiếu sai → 409',
      'POST',
      messages,
      'Cố ý gửi version 999999 thay vì version hiện tại. Không cập nhật phiếu.',
      {
        body: {
          client_msg_id: turn('stale'),
          type: 'ACTION',
          action: {
            type: 'EDIT_DRAFT',
            draft_id: '{{draftId}}',
            version: 999999,
            changes: { amount: 700000 },
          },
        },
        tests: status(409),
      },
    ),
    request(
      '06 - Cursor sai → 400',
      'GET',
      `${messages}?limit=2&before=invalid-cursor`,
      'Cố ý gửi cursor không hợp lệ.',
      {
        tests: `${status(400)}\n${parsed}\npm.test('INVALID_CURSOR', () => pm.expect(data.code).to.eql('INVALID_CURSOR'));`,
      },
    ),
    close('07 - Đóng phiên'),
  ],
};

const collection = {
  event: [
    event(
      'test',
      `
if (pm.response.code === 200 && pm.request.url.toString().includes('/messages')) {
  const hasInlineBanks = value => {
    if (Array.isArray(value)) return value.some(hasInlineBanks);
    if (value && typeof value === 'object')
      return Object.prototype.hasOwnProperty.call(value, 'bank_options') || Object.values(value).some(hasInlineBanks);
    return false;
  };
  pm.test('Chat response không kèm danh mục ngân hàng', () => {
    pm.expect(hasInlineBanks(pm.response.json())).to.eql(false);
  });
  const response = pm.response.json();
  if (response.assistant_message) {
    pm.test('Nội dung và trạng thái phiếu chỉ nằm trong assistant_message', () => {
      pm.expect(Object.keys(response).sort()).to.deep.eql(['chat_id','turn_id','phase','image_enabled','user_message','assistant_message'].sort());
      pm.expect(response.assistant_message.blocks).to.be.an('array');
      pm.expect(response.assistant_message).to.have.property('active_draft');
    });
  }
}
`,
    ),
  ],
  info: {
    _postman_id: 'f92d482e-2a4c-4d30-9f85-b5a285691f9a',
    name: 'SAMI ChatPay - Local demo (ordered)',
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
    description:
      'Import kèm SAMI-Local.postman_environment.json, chọn environment SAMI Local. Chạy từng folder từ trên xuống hoặc Run collection (1 iteration). Mỗi folder có phiên riêng và tự đóng ở cuối. Tất cả biến ngữ cảnh được lưu trong collection; không tự tạo Environment variable chatId/draftId/draftVersion/cursor. Local Java Chat API + Azure AI + fixture SacomPay. Demo dừng ở phiếu; chưa chuyển tiền/MFA. README cùng thư mục ghi thứ tự đầy đủ. Không dùng collection này cho Chat Azure vì contract/xác thực khác.',
  },
  auth: { type: 'bearer', bearer: [{ key: 'token', value: '{{token}}', type: 'string' }] },
  variable: [
    { key: 'baseUrl', value: 'http://127.0.0.1:8080', type: 'string' },
    { key: 'token', value: 'demo-alice', type: 'string' },
    {
      key: 'vietqrNoAmountBase64',
      value: (
        await readFile(new URL('contracts/fixtures/vietqr/vietqr-no-amount.png', root))
      ).toString('base64'),
      type: 'string',
    },
    {
      key: 'vietqrAmountBase64',
      value: (
        await readFile(new URL('contracts/fixtures/vietqr/vietqr-amount.png', root))
      ).toString('base64'),
      type: 'string',
    },
  ],
  item: [main, selection, qr, negative],
};
const environment = {
  id: '3e359dd3-e4ac-4572-a2bf-5ed959835f68',
  name: 'SAMI Local',
  values: [
    { key: 'baseUrl', value: 'http://127.0.0.1:8080', enabled: true, type: 'default' },
    { key: 'token', value: 'demo-alice', enabled: true, type: 'default' },
  ],
  _postman_variable_scope: 'environment',
};
await mkdir(output, { recursive: true });
await writeFile(new URL('SAMI-ChatPay.postman_collection.json', output), json(collection) + '\n');
await writeFile(new URL('SAMI-Local.postman_environment.json', output), json(environment) + '\n');
console.log(
  `Generated ${collection.item.length} folders / ${collection.item.reduce((total, folder) => total + folder.item.length, 0)} requests.`,
);
