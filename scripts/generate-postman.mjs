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
const draft = (data.assistant_message.blocks || []).find(block => ['transfer_draft','topup_draft'].includes(block.type))?.draft;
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
    item.request.body.raw = item.request.body.raw.replace(
      /"({{(?:draftVersion|topupEditBaseVersion)}})"/g,
      '$1',
    );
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
  'topupReplay',
  'topupDraftId',
  'topupEditBaseVersion',
  'topupEditReplay',
];
const reset = `${json(sessionKeys)}.forEach(key => pm.collectionVariables.unset(key));`;
function open(name = '01 - Mở phiên mới', token) {
  return request(
    name,
    'POST',
    `${api}/chats`,
    'Chạy đầu tiên trong mỗi folder. Tạo runId mới và tự lưu chatId; không mở lại phiên đã đóng.',
    {
      token,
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
function close(name, token) {
  return request(
    name,
    'DELETE',
    `${api}/chats/{{chatId}}`,
    'Đóng phiên của folder này; HTTP 204. Bắt đầu lại từ mở phiên nếu muốn chạy lại.',
    {
      token,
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

const topup = {
  name: '05 - Nạp điện thoại: bổ sung → retry → sửa → lịch sử → đổi nghiệp vụ',
  item: [
    open(),
    request(
      '02 - Nhập số điện thoại, thiếu mệnh giá',
      'POST',
      messages,
      'Tạo phiếu nạp, không tạo phiếu chuyển khoản.',
      {
        body: text('topup-start', 'Nạp cho số 0981234567'),
        tests: successDraft(
          'NEED_INFO',
          "pm.test('SĐT và loại phiếu',()=>{pm.expect(draft.phone_number).to.eql('0981234567');pm.expect(draft.task_type).to.eql('mobile.topup');});pm.collectionVariables.set('topupDraftId',draft.draft_id);",
        ),
      },
    ),
    request(
      '03 - Bổ sung 50k',
      'POST',
      messages,
      'Cùng phiếu, kiểm mệnh giá, nguồn tiền và hạn mức.',
      {
        body: text('topup-fill', '50k'),
        tests: successDraft(
          'ENOUGH_INFO',
          "pm.test('Cùng phiếu, đúng tiền',()=>{pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('topupDraftId'));pm.expect(draft.amount).to.eql(50000);pm.expect(draft.total_amount).to.eql(50000);});pm.collectionVariables.set('topupReplay',JSON.stringify(data));",
        ),
      },
    ),
    request(
      '04 - Retry cùng lượt 50k',
      'POST',
      messages,
      'Không gọi AI hoặc cập nhật phiếu lần nữa.',
      {
        body: text('topup-fill', '50k'),
        tests: successDraft(
          'ENOUGH_INFO',
          "pm.test('Replay giữ nguyên',()=>pm.expect(data).to.deep.eql(JSON.parse(pm.collectionVariables.get('topupReplay'))));",
        ),
      },
    ),
    request('05 - Sửa 100k và đổi nguồn', 'POST', messages, 'Action xử lý cục bộ, không gọi AI.', {
      body: edit('topup-edit', { amount: 100000, source_account_ref: 'source-reserve' }),
      tests: successDraft(
        'ENOUGH_INFO',
        "pm.test('Đổi nguồn và tiền',()=>{pm.expect(draft.amount).to.eql(100000);pm.expect(draft.source_account.ref).to.eql('source-reserve');});",
      ),
    }),
    request('06 - Sửa số điện thoại', 'POST', messages, 'Nhà mạng được xác định lại từ fixture.', {
      body: edit('topup-phone', { phone_number: '0912345678' }),
      tests: successDraft(
        'ENOUGH_INFO',
        "pm.test('SĐT mới',()=>pm.expect(draft.phone_number).to.eql('0912345678'));",
      ),
    }),
    request('07 - Mệnh giá 70k không hỗ trợ', 'POST', messages, 'Không tự làm tròn mệnh giá.', {
      body: edit('topup-unsupported', { amount: 70000 }),
      tests: successDraft(
        'NEED_INFO',
        "pm.test('Giữ SĐT, để trống tiền',()=>{pm.expect(draft.phone_number).to.eql('0912345678');pm.expect(draft.amount).to.eql(null);});",
      ),
    }),
    request('08 - Chọn lại 50k', 'POST', messages, 'Điền lại từ danh mục hợp lệ.', {
      body: edit('topup-valid', { amount: 50000 }),
      tests: successDraft('ENOUGH_INFO'),
    }),
    request(
      '09 - Đọc lịch sử nạp',
      'GET',
      messages + '?limit=2',
      'Snapshot topup còn đủ dữ liệu.',
      {
        tests:
          status(200) +
          '\n' +
          parsed +
          "\npm.test('Có phiếu nạp trong lịch sử',()=>pm.expect(JSON.stringify(data.items)).to.include('topup_draft'));",
      },
    ),
    request(
      '10 - Chuyển sang chuyển khoản',
      'POST',
      messages,
      'Đóng phiếu nạp cũ và tạo phiếu chuyển tiền.',
      {
        body: text('topup-to-transfer', 'Chuyển mẹ 500k'),
        tests: successDraft(
          'ENOUGH_INFO',
          "pm.test('Phiếu khác, không lẫn SĐT',()=>{pm.expect(draft.draft_id).not.to.eql(pm.collectionVariables.get('topupDraftId'));pm.expect(draft).not.to.have.property('phone_number');});",
        ),
      },
    ),
    request('11 - Action trên phiếu nạp cũ', 'POST', messages, 'ID đã đóng phải bị từ chối.', {
      body: {
        client_msg_id: turn('topup-stale'),
        type: 'ACTION',
        action: {
          type: 'EDIT_DRAFT',
          draft_id: '{{topupDraftId}}',
          version: 1,
          changes: { amount: 50000 },
        },
      },
      tests: status(409),
    }),
    request('12 - Nạp đủ thông tin một lượt', 'POST', messages, 'Tạo phiếu nạp mới.', {
      body: text('topup-one-shot', 'Nạp 50k cho số 0981234567'),
      tests: successDraft(
        'ENOUGH_INFO',
        "pm.test('Một lượt đủ thông tin',()=>{pm.expect(draft.phone_number).to.eql('0981234567');pm.expect(draft.amount).to.eql(50000);});",
      ),
    }),
    request(
      '13 - Hủy phiếu nạp',
      'POST',
      messages,
      'Giữ phiên và lịch sử; không có giao dịch thật.',
      {
        body: text('topup-cancel', 'Hủy nạp tiền'),
        tests:
          status(200) +
          '\n' +
          parsed +
          '\n' +
          phase('CHAT') +
          "\npm.test('Không còn phiếu hiện hành',()=>pm.expect(data.assistant_message.active_draft).to.eql(null));",
      },
    ),
    close('14 - Đóng phiên'),
  ],
};
const topupLimit = {
  name: '06 - Nạp điện thoại vượt hạn mức demo',
  item: [
    open('01 - Mở phiên demo-bob', 'demo-bob'),
    request(
      '02 - 50k vượt hạn mức nạp còn lại 20k',
      'POST',
      messages,
      'Không được đánh dấu đủ điều kiện.',
      {
        token: 'demo-bob',
        body: text('topup-limit', 'Nạp 50k cho số 0981234567'),
        tests: successDraft(
          'NEED_EDIT',
          "pm.test('Phiếu chưa sẵn sàng',()=>pm.expect(draft.status).to.eql('PENDING_INPUT'));",
        ),
      },
    ),
    close('03 - Đóng phiên demo-bob', 'demo-bob'),
  ],
};

const topupCorrection = edit('topup-checked-edit', { amount: 100000 });
topupCorrection.action.version = '{{topupEditBaseVersion}}';
const topupValidation = {
  name: '07 - Nạp điện thoại: thiếu SĐT → validation → retry → conflict',
  description:
    'Chạy tuần tự. HTTP 400/409 ở ca âm là kết quả mong đợi. Không thực hiện giao dịch nạp.',
  item: [
    open(),
    request('02 - Nạp 50k, thiếu SĐT', 'POST', messages, 'Giữ mệnh giá và hỏi số điện thoại.', {
      body: text('topup-no-phone', 'Nạp điện thoại 50k'),
      tests: successDraft(
        'NEED_INFO',
        "pm.test('Thiếu SĐT, giữ 50k',()=>{pm.expect(draft.task_type).to.eql('mobile.topup');pm.expect(draft.phone_number).to.eql(null);pm.expect(draft.amount).to.eql(50000);pm.expect(draft.missing_fields).to.include('phone_number');});pm.collectionVariables.set('topupDraftId',draft.draft_id);",
      ),
    }),
    request('03 - Bổ sung SĐT', 'POST', messages, 'Cập nhật cùng phiếu nạp.', {
      body: text('topup-fill-phone', '0981234567'),
      tests: successDraft(
        'ENOUGH_INFO',
        "pm.test('Cùng phiếu, đủ dữ liệu',()=>{pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('topupDraftId'));pm.expect(draft.phone_number).to.eql('0981234567');pm.expect(draft.amount).to.eql(50000);});",
      ),
    }),
    request('04 - SĐT không hợp lệ → 400', 'POST', messages, 'Từ chối đầu vào; phiếu không đổi.', {
      body: edit('topup-invalid-phone', { phone_number: '123' }),
      tests: `${status(400)}\n${parsed}\npm.test('INVALID_REQUEST',()=>pm.expect(data.code).to.eql('INVALID_REQUEST'));`,
    }),
    request(
      '05 - Sửa ngân hàng trên phiếu nạp → 400',
      'POST',
      messages,
      'Field chuyển tiền không thuộc phiếu nạp.',
      {
        body: edit('topup-wrong-field', { bank_code: '970436' }),
        tests: `${status(400)}\n${parsed}\npm.test('INVALID_REQUEST',()=>pm.expect(data.code).to.eql('INVALID_REQUEST'));`,
      },
    ),
    request(
      '06 - Sửa mệnh giá 100k',
      'POST',
      messages,
      'Lưu version gốc để retry đúng cả payload.',
      {
        body: topupCorrection,
        before:
          "pm.collectionVariables.set('topupEditBaseVersion',pm.collectionVariables.get('draftVersion'));",
        tests: successDraft(
          'ENOUGH_INFO',
          "pm.test('Cùng phiếu, tăng version, đúng tổng tiền',()=>{pm.expect(draft.draft_id).to.eql(pm.collectionVariables.get('topupDraftId'));pm.expect(draft.version).to.be.above(Number(pm.collectionVariables.get('topupEditBaseVersion')));pm.expect(draft.amount).to.eql(100000);pm.expect(draft.total_amount).to.eql(100000);});pm.collectionVariables.set('topupEditReplay',JSON.stringify(data));",
        ),
      },
    ),
    request(
      '07 - Retry nguyên action 100k',
      'POST',
      messages,
      'Giữ ID, version gốc và payload của bước 06.',
      {
        body: topupCorrection,
        tests: successDraft(
          'ENOUGH_INFO',
          "pm.test('Replay không đổi message/version',()=>pm.expect(data).to.deep.eql(JSON.parse(pm.collectionVariables.get('topupEditReplay'))));",
        ),
      },
    ),
    request(
      '08 - Cùng ID nhưng đổi mệnh giá → 409',
      'POST',
      messages,
      'Không ghi đè lượt đã hoàn tất.',
      {
        body: {
          ...topupCorrection,
          action: { ...topupCorrection.action, changes: { amount: 200000 } },
        },
        tests: `${status(409)}\n${parsed}\npm.test('IDEMPOTENCY_CONFLICT',()=>pm.expect(data.code).to.eql('IDEMPOTENCY_CONFLICT'));`,
      },
    ),
    request('09 - Version cũ → 409', 'POST', messages, 'ID mới nhưng version 1 đã hết hiệu lực.', {
      body: {
        client_msg_id: turn('topup-old-version'),
        type: 'ACTION',
        action: {
          type: 'EDIT_DRAFT',
          draft_id: '{{draftId}}',
          version: 1,
          changes: { amount: 50000 },
        },
      },
      tests: `${status(409)}\n${parsed}\npm.test('STALE_OPTION',()=>pm.expect(data.code).to.eql('STALE_OPTION'));`,
    }),
    request(
      '10 - Lịch sử giữ phiếu 100k',
      'GET',
      messages + '?limit=2',
      'Các ca âm và retry không tạo tin/phiếu mới.',
      {
        tests: `${status(200)}\n${parsed}\nconst draft=data.items.flatMap(m=>m.blocks||[]).find(b=>b.type==='topup_draft')?.draft;\npm.test('Phiếu không bị các ca âm sửa đổi',()=>{pm.expect(data.items).to.have.length(2);pm.expect(draft.amount).to.eql(100000);pm.expect(draft.version).to.eql(Number(pm.collectionVariables.get('draftVersion')));});`,
      },
    ),
    close('11 - Đóng phiên'),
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
  item: [main, selection, qr, negative, topup, topupLimit, topupValidation],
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

const localKeys = new Set([
  ...sessionKeys,
  'runId',
  'baseUrl',
  'token',
  ...collection.variable.map((v) => v.key),
]);
const localName = (key) => 'sami' + key[0].toUpperCase() + key.slice(1);
function namespace(value, script = false) {
  if (typeof value === 'string') {
    let text = value.replace(/{{([^{}]+)}}/g, (all, key) =>
      localKeys.has(key) ? '{{' + localName(key) + '}}' : all,
    );
    if (script)
      for (const key of localKeys)
        text = text
          .replaceAll("'" + key + "'", "'" + localName(key) + "'")
          .replaceAll('"' + key + '"', '"' + localName(key) + '"');
    return text;
  }
  if (Array.isArray(value)) return value.map((item) => namespace(item, script));
  if (value && typeof value === 'object')
    return Object.fromEntries(
      Object.entries(value).map(([key, item]) => [key, namespace(item, script || key === 'exec')]),
    );
  return value;
}
const localCollection = namespace(collection);
localCollection.variable.forEach((v) => (v.key = localName(v.key)));
const localEnvironment = {
  ...environment,
  values: environment.values.map((v) => ({ ...v, key: localName(v.key) })),
};

await mkdir(output, { recursive: true });
await writeFile(
  new URL('SAMI-ChatPay.postman_collection.json', output),
  json(localCollection) + '\n',
);
await writeFile(
  new URL('SAMI-Local.postman_environment.json', output),
  json(localEnvironment) + '\n',
);
const topupCollection = {
  ...localCollection,
  info: {
    ...localCollection.info,
    _postman_id: '7277624d-93fc-4dda-991c-bb0e5eb80c03',
    name: 'SAMI Mobile Topup - Local demo (ordered)',
    description:
      'Import kèm SAMI-Local.postman_environment.json. Chạy từng folder từ trên xuống: 05 luồng nạp cơ bản, 06 hạn mức demo-bob, 07 thiếu SĐT/validation/retry/conflict. Mỗi folder tự mở và đóng phiên. Azure AI được gọi qua Chat Service local; chỉ tạo phiếu kiểm tra, không nạp thật.',
  },
  variable: localCollection.variable.filter((v) => !v.key.startsWith('samiVietqr')),
  item: localCollection.item.slice(4),
};
await writeFile(
  new URL('SAMI-Mobile-Topup.postman_collection.json', output),
  json(topupCollection) + '\n',
);
console.log(
  `Generated ${collection.item.length} folders / ${collection.item.reduce((total, folder) => total + folder.item.length, 0)} requests.`,
);
