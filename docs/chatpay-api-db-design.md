# SAMI ChatPay — Thiết kế API và cơ sở dữ liệu

**Mục đích:** Tài liệu review contract request/response, trạng thái database và migration cho demo SAMI ChatPay.  
**Phạm vi:** Chat Service dừng ở phiếu chuyển tiền để khách kiểm tra. Chưa thực thi Fund Transfer, MFA, trừ tiền hay callback ngân hàng.  
**Phiên bản tài liệu:** 1.0  
**Ngày cập nhật:** 20/11/2026

## Mục lục

1. Phạm vi và nguyên tắc
2. Contract request
3. Contract response
4. Lịch sử và cursor
5. Mã lỗi
6. Luồng xử lý một lượt
7. Schema database
8. Mẫu dữ liệu và luồng ví dụ
9. Migration và truy cập dữ liệu
10. Quy tắc đồng bộ
11. Hướng tối ưu production
12. Phạm vi chưa có trong demo
13. Quy ước remote/local

## 1. Phạm vi và nguyên tắc

### 1.1 Thành phần

- React đóng vai Mobile trong demo.
- Chat Service xử lý phiên, tin nhắn, phiếu, VietQR, danh bạ và kiểm chứng dữ liệu.
- AI mock nhận HTTP đồng bộ `/internal/ai/v1/understand`.
- Oracle là nguồn dữ liệu chính khi chạy môi trường demo/prod; H2 dùng local.
- Redis điều phối khóa theo `chatId` khi nhiều instance; Oracle vẫn kiểm soát idempotency, ownership và version.
- Liquibase quản lý migration; Hibernate chỉ validate schema.

### 1.2 Nguyên tắc API

- Đầu vào và đầu ra JSON.
- Lượt gửi ảnh dùng JSON/base64 cho demo; giới hạn mặc định 2 MiB.
- `client_msg_id` là ID do client sinh và được giữ nguyên khi retry.
- Cùng `(chat_id, client_message_id)` và cùng payload trả lại response đã lưu.
- Cùng ID nhưng payload khác trả `409 IDEMPOTENCY_CONFLICT`.
- Action phải dùng đúng `draft_id` và `version` đang hoạt động.
- Tài khoản STK luôn gửi/dựng dưới dạng chuỗi để giữ số 0 đầu.
- Mọi response tiền tệ dùng số nguyên VND.

## 2. Request API

### 2.1 Mở phiên

```http
POST /sami/v1/chats
Authorization: Bearer demo-alice
Content-Type: application/json
```

```json
{
  "language": "vi"
}
```

Response:

```json
{
  "chat_id": "c554a540-5b54-46bf-a21c-8762800eecc2",
  "feature_enabled": true,
  "resumed": false,
  "greeting_message": {
    "message_id": "server-greeting-001",
    "role": "SAMI",
    "blocks": []
  }
}
```

### 2.2 Gửi tin text

```http
POST /sami/v1/chats/{chatId}/messages
Authorization: Bearer demo-alice
Content-Type: application/json
```

```json
{
  "client_msg_id": "72a2cee4-7286-4b1c-978a-054409e27d28-transfer",
  "type": "TEXT",
  "text": "Chuyển mẹ tiền chợ",
  "language": "vi"
}
```

Các trường:

| Trường | Bắt buộc | Kiểu | Quy tắc |
|---|---:|---|---|
| `client_msg_id` | Có | string | 1–128 ký tự; giữ nguyên khi retry |
| `type` | Có | enum | `TEXT`, `IMAGE`, `ACTION` |
| `text` | Khi TEXT | string | Tối đa 500 ký tự |
| `language` | Có | enum | `vi`, `en` |
| `image` | Khi IMAGE | object | `media_type`, `data_base64` |
| `action` | Khi ACTION | object | `SELECT_OPTION` hoặc `EDIT_DRAFT` |

### 2.3 Gửi ảnh

```json
{
  "client_msg_id": "qr-turn-001",
  "type": "IMAGE",
  "language": "vi",
  "image": {
    "media_type": "image/png",
    "data_base64": "<base64-png>"
  }
}
```

Media type demo:

- `image/png`
- `image/jpeg`

Không gửi prefix `data:image/png;base64,` trong `data_base64`.

### 2.4 Chọn option

```json
{
  "client_msg_id": "select-turn-001",
  "type": "ACTION",
  "language": "vi",
  "action": {
    "type": "SELECT_OPTION",
    "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
    "version": 1,
    "option_ref": "beneficiary-1"
  }
}
```

Option ref phải thuộc đúng session, draft và version. Option từ response cũ không được dùng lại.

### 2.5 Sửa phiếu

```json
{
  "client_msg_id": "edit-turn-001",
  "type": "ACTION",
  "language": "vi",
  "action": {
    "type": "EDIT_DRAFT",
    "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
    "version": 1,
    "changes": {
      "bank_code": "970407",
      "account_no": "19036789012345",
      "amount": 600000,
      "reference": "Tien cho"
    }
  }
}
```

Các field có thể sửa:

- `bank_code`
- `account_no`
- `amount`
- `reference`
- `source_account_ref`

### 2.6 Đọc lịch sử

```http
GET /sami/v1/chats/{chatId}/messages?limit=20&before={cursor}
Authorization: Bearer demo-alice
```

Không truyền `before` ở trang đầu. Response trả tin mới nhất trước trong truy vấn, sau đó sắp xếp items theo thứ tự cũ → mới để React prepend.

### 2.7 Kết thúc phiên

```http
DELETE /sami/v1/chats/{chatId}
Authorization: Bearer demo-alice
```

Response thành công: `204 No Content`.

## 3. Response gửi lượt

Response mẫu rút gọn:

```json
{
  "chat_id": "c554a540-5b54-46bf-a21c-8762800eecc2",
  "turn_id": "312b1670-c9ab-4a27-911f-c6a15afe71ab",
  "phase": "NEED_INFO",
  "image_enabled": true,
  "user_message": {
    "message_id": "user-message-id",
    "sequence": 2,
    "role": "USER",
    "created_at": "2026-11-20T08:47:22Z",
    "client_msg_id": "client-message-id",
    "text": "Chuyển mẹ tiền chợ"
  },
  "assistant_message": {
    "message_id": "sami-message-id",
    "sequence": 3,
    "role": "SAMI",
    "created_at": "2026-11-20T08:47:23Z",
    "blocks": [
      {
        "type": "text",
        "tb_code": "DEMO-ASK-AMOUNT",
        "content": "Quý khách muốn chuyển bao nhiêu?"
      },
      {
        "type": "transfer_draft",
        "draft": {}
      },
      {
        "type": "amount_suggestions",
        "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
        "version": 1,
        "values": [
          100000,
          200000,
          500000
        ]
      }
    ],
    "active_draft": {
      "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
      "version": 1
    }
  }
}
```

### 3.1 Trường response

| Trường | Ý nghĩa |
|---|---|
| `chat_id` | Phiên chat |
| `turn_id` | Lượt server vừa xử lý |
| `phase` | Trạng thái hội thoại hiện tại |
| `assistant_message.blocks[].draft.status` | Trạng thái trong block transfer_draft |
| `assistant_message.blocks` | Nội dung React render, cùng cấu trúc tin lịch sử |
| `user_message` | Tin khách vừa gửi |
| `assistant_message` | Tin Sami lưu trong lịch sử |
| `assistant_message.active_draft` | Phiếu đang hoạt động, null sau khi đóng/hủy phiếu |
| `image_enabled` | Cho phép gửi ảnh ở lượt tiếp theo |

### 3.2 Phase

| Phase | Ý nghĩa |
|---|---|
| `CHAT` | Chat hoặc hướng dẫn, không phải nhánh phiếu |
| `NEED_INFO` | Phiếu tồn tại nhưng còn field thiếu/lỗi |
| `NEED_SELECTION` | Cần chọn người nhận hoặc ứng viên |
| `ENOUGH_INFO` | Đủ dữ liệu để khách xem phiếu; chưa chuyển tiền |

### 3.3 Draft status

| Status | Ý nghĩa |
|---|---|
| `PENDING_INPUT` | Thiếu hoặc sai field |
| `PENDING_CONFIRM` | Đủ dữ liệu và đang ở trạng thái kiểm tra |
| `CLOSED` | Phiếu không còn sửa hoặc session đã kết thúc |

### 3.4 Block types

| Block | Bắt buộc chứa |
|---|---|
| `text` | `content`, tùy chọn `tb_code` |
| `notice` | `content`, `level` |
| `transfer_draft` | `draft` |
| `amount_suggestions` | `draft_id`, `version`, `values` |
| `option_list` | `draft_id`, `version`, `options` |
| `quick_replies` | `options` |

### 3.5 Transfer draft

```json
{
  "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
  "version": 1,
  "status": "PENDING_INPUT",
  "source_account": {
    "ref": "source-demo",
    "display": "SacomPay •• 6789"
  },
  "target_bank": {
    "code": "970415",
    "name": "VietinBank"
  },
  "target_account": "107870001234",
  "beneficiary_name": "NGUYEN THI MAI",
  "amount": null,
  "transfer_content": "tien cho",
  "sources": {
    "reference": "text",
    "bank": "beneficiary",
    "account_no": "beneficiary",
    "source_account": "default",
    "beneficiary_name": "name_inquiry"
  },
  "field_states": {
    "bank": "filled",
    "account_no": "filled",
    "beneficiary_name": "verified",
    "amount": "missing",
    "source_account": "filled",
    "reference": "filled"
  },
  "missing_fields": ["amount"],
  "source_options": [],
  "is_new_recipient": false,
  "review_ready": false,
  "action_button": {
    "enabled": false,
    "label": "Chưa hỗ trợ chuyển tiền trong demo"
  }
}
```

| Nhóm | Ý nghĩa |
|---|---|
| ID/version | Định danh và fencing action |
| Account/destination | Tài khoản nguồn và người thụ hưởng |
| Sources | Dữ liệu đến từ text, ảnh, danh bạ, lookup |
| Field states | `missing`, `filled`, `verified`, `warning`, `error` |
| Missing fields | Danh sách field Chat đang hỏi |
| Options | Danh sách ngân hàng/tài khoản nguồn cho UI |
| Review/action | Trạng thái đủ để review và action có được bật không |

## 4. Response lịch sử

### 4.1 Lịch sử cursor

```json
{
  "items": [
    {
      "message_id": "server-001",
      "sequence": 1,
      "role": "USER",
      "created_at": "2026-11-19T18:24:44.355718800Z",
      "client_msg_id": "client-001",
      "text": "Chuyển mẹ tiền chợ",
      "blocks": null
    },
    {
      "message_id": "server-002",
      "sequence": 2,
      "role": "SAMI",
      "created_at": "2026-11-19T18:24:44.369710600Z",
      "blocks": [],
      "active_draft": {
        "draft_id": "8442a53a-7e03-4cc2-ae5f-4bdc2675426d",
        "version": 1
      }
    }
  ],
  "next_cursor": "eyJjaGF0SWQiOi...",
  "has_more": true
}
```

Lưu ý:

- `items` trả theo thứ tự cũ → mới.
- Cursor gắn với đúng `chatId` và sequence.
- Cursor sai định dạng/sai phiên trả `400 INVALID_CURSOR`.
- Đọc lịch sử của chủ khác trả `404` hoặc lỗi không tiết lộ phiên.
- Cursor hết trang: `next_cursor = null`, `has_more = false`.

## 5. Mã lỗi chính

| HTTP | Code | Khi nào |
|---:|---|---|
| 400 | `INVALID_CURSOR` | Cursor sai hoặc thuộc phiên khác |
| 400 | `VALIDATION_ERROR` | Field/type/payload không hợp lệ |
| 404 | `CHAT_NOT_FOUND` | Session không tồn tại hoặc chủ khác |
| 409 | `TURN_IN_PROGRESS` | Một lượt đang xử lý cho session |
| 409 | `TURN_FAILED` | Lượt đã thất bại; gửi lượt mới với client ID mới |
| 409 | `TURN_OBSOLETE` | Phiếu đã đổi ID/version so với lúc nhận lượt |
| 409 | `IDEMPOTENCY_CONFLICT` | Cùng client ID nhưng payload khác |
| 409 | `STALE_DRAFT_VERSION` | Action dùng version/draft không còn mới |
| 413 | `IMAGE_TOO_LARGE` | Ảnh vượt giới hạn |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Media type không hỗ trợ |

## 6. Luồng xử lý một lượt

```text
POST message
  -> xác thực owner/chat state
  -> xác thực input và media
  -> tạo payload hash
  -> tìm (chat_id, client_message_id)
       -> COMPLETE: trả replay_json
       -> PENDING: trả 409 TURN_IN_PROGRESS
       -> FAILED: trả 409 TURN_FAILED
       -> cùng ID khác payload: trả 409 IDEMPOTENCY_CONFLICT
       -> chưa có: tiếp tục
  -> acquire Redis lease theo chatId
  -> transaction 1:
       ghi chat_message USER
       ghi chat_turn PENDING
       commit
  -> xử lý ACTION hoặc gọi AI/VietQR/fixture
  -> kiểm chứng ngân hàng, STK, tên, amount
  -> transaction 2:
       cập nhật transfer_draft bằng điều kiện draft ID + version nếu có thay đổi
       ghi chat_message SAMI
       ghi replay_json và COMPLETE turn
       commit
  -> release Redis lease
  -> trả response
```

Không mở transaction xuyên lời gọi AI hoặc VietQR. Redis lease là serialization trong multi-instance; Oracle/H2 vẫn là authority cho dữ liệu và replay.

### 6.1 Trạng thái lượt treo

- `PENDING` có deadline.
- Attempt hết hạn có thể được reclaim bởi attempt mới.
- Attempt cũ không được ghi nếu token không còn ownership.
- Draft completion và reclaim phải kiểm cả `base_draft_id` lẫn `base_version` với phiếu hiện hành; hai phiếu khác nhau có thể cùng version 1.
- Process chết giữa hai transaction không tạo response đôi vì `(chat_id, client_message_id)` vẫn là unique key.

## 7. Schema database

### 7.1 Tổng quan

```text
chat_session
  ├── chat_message
  ├── chat_turn
  └── transfer_draft
```

Bốn bảng không phải lưu dữ liệu trùng; mỗi bảng giữ một trách nhiệm.

### 7.2 Bảng `chat_session`

| Cột | Kiểu demo | Ý nghĩa | State/ràng buộc |
|---|---|---|---|
| `chat_id` | varchar64 | Khóa phiên | PK |
| `owner_id` | varchar64 | Chủ phiên | Không null |
| `state` | varchar16 | Trạng thái phiên | `ACTIVE`, `CLOSED` |
| `next_seq` | bigint | Sequence tin tiếp theo | DB mặc định 1; ứng dụng đặt 2 sau tin chào |
| `current_draft_id` | varchar64 | Phiếu hiện hành trong transfer_draft | Nullable; cùng chat_id |
| `image_failures` | integer/NUMBER(10) | Số lần gửi ảnh thất bại liên tiếp | Mặc định 0; không null |

State:

- `ACTIVE`: nhận TEXT, IMAGE, ACTION.
- `CLOSED`: không nhận lượt mới.

Indexes/constraints:

- PK `chat_id`.
- `owner_id` dùng cho kiểm tra mọi endpoint.
- Session lock dùng cập nhật/row lock khi mutation.

### 7.3 Bảng `chat_message`

| Cột | Kiểu demo | Ý nghĩa | Ràng buộc |
|---|---|---|---|
| `message_id` | varchar64 | ID tin server | PK |
| `chat_id` | varchar64 | Phiên sở hữu | FK `chat_session` |
| `seq` | bigint | Thứ tự tin trong phiên | Không null |
| `created_at` | bigint | Thời gian tạo | Không null |
| `body_json` | CLOB | Tin và snapshot block | Không null |

Unique:

```sql
CONSTRAINT uq_message_seq UNIQUE(chat_id, seq)
```

Index lịch sử:

```sql
CREATE INDEX ix_chat_message_page
ON chat_message(chat_id, seq DESC);
```

Mục đích:

- USER lưu text, client message ID và local attachment metadata.
- SAMI lưu blocks đã render, được snapshot tại thời điểm tạo.
- `seq` làm keyset pagination ổn định.

### 7.4 Bảng `chat_turn`

| Cột | Kiểu demo | Ý nghĩa | State/ràng buộc |
|---|---|---|---|
| `turn_id` | varchar64 | ID lượt server | PK |
| `chat_id` | varchar64 | Phiên sở hữu | FK session |
| `client_message_id` | varchar128 | ID do client sinh | Không null |
| `payload_hash` | varchar64 | Hash payload canonical | Không null |
| `state` | varchar16 | Trạng thái lượt | `PENDING`, `COMPLETE`, `FAILED` |
| `attempt_token` | varchar64 | Owner attempt hiện tại | Không null |
| `deadline` | bigint | Hạn reclaim attempt | Không null |
| `base_draft_id` | varchar64 | ID phiếu khi nhận lượt | Nullable khi chưa có phiếu |
| `base_version` | integer | Phiên bản draft trước khi xử lý | Không null; 0 khi chưa có phiếu |
| `user_message_id` | varchar64 | Tin user của lượt | FK message |
| `replay_json` | CLOB | Response hoàn tất để replay | Nullable |

Unique:

```sql
CONSTRAINT uq_turn_client UNIQUE(chat_id, client_message_id)
```

Index:

```sql
CREATE INDEX ix_turn_pending ON chat_turn(chat_id, state, deadline);
```

State lượt:

```text
PENDING -> COMPLETE
PENDING -> FAILED
PENDING -> PENDING khi reclaim bởi attempt mới
```

Rule:

- Replay chỉ khi `state = COMPLETE` và payload hash trùng.
- Payload hash khác tạo conflict.
- PENDING đang trong deadline tạo TURN_IN_PROGRESS.
- FAILED là trạng thái cuối: retry cùng ID trả 409 TURN_FAILED; client gửi lượt mới với ID mới.
- Đóng phiên chuyển mọi lượt PENDING sang FAILED và chặn completion muộn.
- Attempt cũ không được ghi nếu token không còn sở hữu.

### 7.5 Bảng `transfer_draft`

| Cột | Kiểu demo | Ý nghĩa | Ràng buộc |
|---|---|---|---|
| `draft_id` | varchar64 | ID phiếu | PK |
| `chat_id` | varchar64 | Phiên sở hữu | FK session |
| `version` | integer | Phiên bản hiện tại của phiếu | Tăng khi nội dung đổi |
| `body_json` | CLOB | Nội dung hiện tại | Không null |

Mỗi phiếu chỉ có một dòng hiện tại. Cập nhật dùng điều kiện `(draft_id, chat_id, version)`; phiếu mới bắt đầu ở version 1. `chat_message.body_json` giữ snapshot bất biến để đọc lịch sử; `chat_turn.replay_json` giữ response đúng lượt để retry. Không dựng lại tin cũ từ phiếu hiện tại.

Phiếu bị hủy được lưu với trạng thái `CLOSED`, phiên bỏ `current_draft_id`. Phiếu mới có ID mới và version bắt đầu lại từ 1.

### 7.6 Quan hệ dữ liệu

```text
chat_session
  ├── chat_message(chat_id)
  ├── chat_turn(chat_id)
  └── transfer_draft(chat_id)

chat_turn.user_message_id -> chat_message.message_id
(chat_id, client_message_id) -> replay_turn
draft_id -> mutable_current_draft
chat_session.current_draft_id -> transfer_draft.draft_id (cùng chat_id)
chat_message.body_json -> immutable_render_snapshot
(chat_id, seq) -> history_keyset
```

## 8. Mẫu dữ liệu và luồng ví dụ

Ví dụ hai lượt:

```text
Chuyển mẹ tiền chợ
  -> session ACTIVE
  -> turn PENDING
  -> draft v1 PENDING_INPUT, amount=null
  -> tin SAMI hỏi amount
  -> turn COMPLETE

500k
  -> cùng session
  -> turn PENDING
  -> draft v2 PENDING_CONFIRM, amount=500000
  -> tin SAMI trả phiếu đủ
  -> turn COMPLETE
```

Ghi lại trong DB:

| Bảng | Dòng được ghi |
|---|---|
| `chat_session` | ACTIVE, next_seq=6 (có tin chào), current_draft_id=draft-001 |
| `chat_message` | USER và SAMI cho lượt 1 và lượt 2 |
| `chat_turn` | Hai turn COMPLETE; mỗi turn có replay JSON |
| `transfer_draft` | Một dòng draft-001, version=2, amount=500000 |

## 9. Migration và lịch sử Liquibase

Schema runtime do Liquibase quản lý; Hibernate chỉ validate. Không dùng `ddl-auto=create/update` để thay đổi schema.

### Bảng hệ thống Liquibase

| Bảng | Vai trò |
|---|---|
| `DATABASECHANGELOG` | Ghi changeset đã chạy, checksum, deployment và trạng thái |
| `DATABASECHANGELOGLOCK` | Khóa migration, tránh hai instance áp dụng cùng lúc |

### Changeset baseline

| Changeset | H2 | Oracle | Kết quả |
|---|---|---|---|
| `001-create-chat-h2` | `V1__chat.sql` | Không chạy | Tạo 4 bảng nghiệp vụ |
| `002-image-attempts-h2` | `V2__image_attempts.sql` | Không chạy | Thêm `chat_session.image_failures` |
| `001-create-chat-oracle` | Không chạy | `V1__chat.sql` | Tạo 4 bảng bằng kiểu Oracle |
| `002-image-attempts-oracle` | Không chạy | `V2__image_attempts.sql` | Thêm `image_failures NUMBER(10)` |
| `003-minimal-draft-schema` | Có | Có | Preflight snapshot/identity, chuyển sang transfer_draft hiện tại, bỏ bảng version và cột snapshot session legacy |

V3 giữ nguyên message/replay đã lưu, chỉ chuyển trạng thái runtime của phiếu. Snapshot công khai của version cũ phải còn trong message/replay trước khi bỏ bảng legacy; thiếu snapshot hoặc identity không nhất quán thì HALT trước DDL. Xem [quy trình và giới hạn migration](database-liquibase.md).

### Quy tắc tiếp nhận DB legacy

- Không đổi/sửa changeset đã chạy.
- Không xóa `flyway_schema_history`.
- Chỉ tiếp nhận schema được marker và opt-in xác nhận.
- Legacy đủ 4 bảng, unique, index và column mới được đánh dấu `MARK_RAN` hoặc bổ sung migration thiếu.
- Schema partial hoặc không nhận diện được phải dừng khởi động.
- Sau tiếp nhận, đổi flag adoption về false trước mở thêm instance.

### Kiểu dữ liệu H2 và Oracle

| Trường | H2 | Oracle |
|---|---|---|
| ID | `VARCHAR(64)` | `VARCHAR2(64 CHAR)` |
| Client message ID | `VARCHAR(128)` | `VARCHAR2(128 CHAR)` |
| Sequence/dùng đếm | `BIGINT` | `NUMBER(19)` |
| Version | `INTEGER` | `NUMBER(10)` |
| Image failures | `INTEGER` | `NUMBER(10)` |
| JSON/snapshot | `CLOB` | `CLOB` |

## 10. Quy tắc đồng bộ

- Redis lease serialize xử lý theo `chatId` trong multi-instance.
- Oracle/H2 unique constraint là authority cuối của idempotency/history.
- Redis key timeout không được dùng để quyết định completion của lượt.
- Session closed làm invalidate tất cả completion/work attempt cũ.
- Stale draft action phải kiểm ownership, chat active, draft ID và version.

## 11. Ranh giới dữ liệu và hướng phát triển

- `chat_session` giữ owner, trạng thái phiên, sequence và con trỏ `current_draft_id`.
- `transfer_draft` giữ nội dung hiện tại của mỗi phiếu; không giữ lại mọi version trong bảng nghiệp vụ runtime.
- `chat_message.body_json` giữ snapshot render bất biến, kể cả phiếu cũ.
- `chat_turn.replay_json` giữ response nguyên lượt và idempotency; `base_draft_id`/`base_version` cùng attempt token bảo vệ completion.
- V3 bỏ bảng version legacy sau khi preflight xác minh snapshot và copy bản hiện tại. Runtime có đúng bốn bảng nghiệp vụ. Snapshot công khai cũ còn trong message/replay; cần backup ngoài DB trước nâng cấp.

Khi cần audit riêng hoặc tìm kiếm field nghiệp vụ, bổ sung thiết kế phù hợp bằng changeset mới. Không gộp chat_turn vào chat_message vì vẫn cần reclaim attempt, deadline, replay và kiểm payload hash.

## 12. Phạm vi chưa có trong demo

- Thực thi Fund Transfer.
- MFA/OTP.
- Trừ tiền và callback ngân hàng.
- FAQ qua `/answer`.
- Tóm tắt `/summarize`.
- Handoff nhân viên.
- Lưu danh bạ sau thành công.
- Mở lại phiên đã đóng.
- Oracle/Redis production thật.
- AI thật thay mock.

## 13. Quy ước cấu trúc remote/local

Chat remote/Azure có wire khác local:

- `client_message_id` thay `client_msg_id`.
- `type=text|action|quick_reply|image` viết thường.
- `action=save|select_option` thay `EDIT_DRAFT|SELECT_OPTION`.
- History dùng `after`, không có local cursor `before/limit`.
- Không có `DELETE /chats/{chatId}` trong OpenAPI remote.

React dùng adapter riêng để chuẩn hóa remote về cùng model local trước khi render block và draft.
