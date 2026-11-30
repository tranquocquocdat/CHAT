import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatController, type ChatApi } from './chat-state';
import { canConfirm, missingFieldHints } from './business-flow';
import { BusinessConfirmation } from './BusinessConfirmation';
import { DraftRequirements } from './DraftRequirements';
import type { ChatMessage, Draft, TaskDraft } from './types';

const transfer: Draft = {
  task_type: 'transfer.domestic',
  draft_id: 'd1',
  version: 1,
  status: 'PENDING_CONFIRM',
  source_account: { ref: 'source-demo', display: 'SacomPay 6789' },
  target_bank: { code: '970436', name: 'VCB' },
  target_account: '0012345678',
  beneficiary_name: 'OFFICIAL NAME',
  amount: 500000,
  transfer_content: 'tien cho',
  missing_fields: [],
};
const message = (draft: TaskDraft | null, sequence = 3): ChatMessage => ({
  message_id: `s${sequence}`,
  role: 'SAMI',
  sequence,
  created_at: '2026-11-26T10:00:00Z',
  text: 'Kiểm tra phiếu',
  draft,
});
function setup(initial: TaskDraft | null = null) {
  let next: TaskDraft = transfer;
  const api: ChatApi = {
    create: async () => ({ chat_id: 'c1', messages: [message(initial, 1)] }),
    post: async () => ({ chat_id: 'c1', messages: [message(next)] }),
    history: async () => ({ items: [message(transfer, 0)], has_more: false, next_cursor: null }),
    close: async () => {},
  };
  return {
    api,
    controller: new ChatController(api),
    next: (draft: TaskDraft) => {
      next = draft;
    },
  };
}

describe('business handoff', () => {
  it('requires server approval and complete typed data for both tasks', () => {
    expect(canConfirm(transfer)).toBe(true);
    expect(canConfirm({ ...transfer, status: 'PENDING_INPUT' })).toBe(false);
    expect(canConfirm({ ...transfer, target_account: null })).toBe(false);
    expect(canConfirm({ ...transfer, missing_fields: ['amount'] })).toBe(false);
    expect(canConfirm({ ...transfer, amount: 0 })).toBe(false);
    expect(canConfirm({ ...transfer, amount: Infinity })).toBe(false);
    expect(canConfirm(null)).toBe(false);
    const topup: TaskDraft = {
      task_type: 'mobile.topup',
      draft_id: 'p1',
      version: 2,
      status: 'PENDING_CONFIRM',
      missing_fields: [],
      source_account: transfer.source_account,
      phone_number: '0981234567',
      provider_code: 'VIETTEL',
      provider_name: 'Viettel',
      amount: 50000,
      fee: 0,
      total_amount: 50000,
    };
    expect(canConfirm(topup)).toBe(true);
    expect(canConfirm({ ...topup, total_amount: null })).toBe(false);
    expect(canConfirm({ ...topup, provider_code: null })).toBe(false);
  });

  it('explains all missing inputs without asking for an invented official name', () => {
    const draft = {
      ...transfer,
      missing_fields: ['bank', 'account_no', 'amount', 'beneficiary_name'],
    };
    const hints = missingFieldHints(draft);
    expect(hints).toContain('Ngân hàng thụ hưởng');
    expect(hints).toContain('Số tài khoản thụ hưởng');
    expect(hints).toContain('Số tiền cần chuyển');
    expect(hints.join(' ')).toContain('kiểm tra ngân hàng và số tài khoản');
    const html = renderToStaticMarkup(<DraftRequirements draft={draft} />);
    expect(html).toContain('Sami cần thêm thông tin');
    expect(html).toContain('nhắn lại');
    expect(renderToStaticMarkup(<DraftRequirements draft={transfer} />)).toBe('');
  });

  it('shows a direct edit form for recipient and amount on transfer confirmation', () => {
    const html = renderToStaticMarkup(
      <BusinessConfirmation
        draft={transfer}
        onBack={() => {}}
        onEdit={() => {}}
        banks={[{ code: '970436', name: 'Vietcombank' }]}
        accounts={[{ ref: 'source-demo', display: 'SacomPay 6789', balance: 20000000 }]}
      />,
    );
    expect(html).toContain('Ẩn chỉnh sửa');
    expect(html).toContain('Ngân hàng thụ hưởng');
    expect(html).toContain('Số tài khoản người nhận');
    expect(html).toContain('Số tiền (VND)');
    expect(html).toContain('Tên thụ hưởng được tra cứu lại');
  });

  it('shows edit failures and retry on the business screen while blocking confirmation during a request', () => {
    const html = renderToStaticMarkup(
      <BusinessConfirmation
        draft={transfer}
        disabled
        feedback="Chưa nhận được kết quả kiểm tra"
        onRetry={() => {}}
        onBack={() => {}}
        onEdit={() => {}}
      />,
    );
    expect(html).toContain('Chưa nhận được kết quả kiểm tra');
    expect(html).toContain('Thử lại kiểm tra');
    expect(html).toMatch(/class="business-confirm-button"[^>]*disabled/);
  });

  it('opens a newly approved draft once and allows explicit reopening', async () => {
    const { controller } = setup();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
    controller.returnToChat();
    expect(controller.getSnapshot().confirmation).toBeNull();
    await controller.loadHistory();
    expect(controller.getSnapshot().confirmation).toBeNull();
    await controller.send({ type: 'TEXT', text: 'kiểm tra lại' });
    expect(controller.getSnapshot().confirmation).toBeNull();
    controller.openConfirmation();
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
    await controller.close();
    expect(controller.getSnapshot().confirmation).toBeNull();
  });

  it('does not auto open history/open snapshots and hands off edited versions once', async () => {
    const { controller, next } = setup(transfer);
    await controller.open();
    expect(controller.getSnapshot().confirmation).toBeNull();
    await controller.send({ type: 'TEXT', text: 'kiểm tra lại phiếu cũ' });
    expect(controller.getSnapshot().confirmation).toBeNull();
    next({ ...transfer, version: 2, amount: 600000 });
    await controller.send({
      type: 'ACTION',
      action: { draft_id: 'd1', version: 1, changes: { amount: 600000 } },
    });
    expect(controller.getSnapshot().confirmation?.version).toBe(2);
    controller.returnToChat();
    next({ ...transfer, version: 3, status: 'PENDING_INPUT' });
    await controller.send({ type: 'TEXT', text: 'sửa' });
    expect(controller.getSnapshot().confirmation).toBeNull();
    controller.openConfirmation();
    expect(controller.getSnapshot().confirmation).toBeNull();
  });

  it('stays in chat until a new transfer response is complete and approved', async () => {
    const { controller, next } = setup();
    next({ ...transfer, status: 'PENDING_INPUT', amount: null, missing_fields: ['amount'] });
    await controller.open();
    await controller.send({ type: 'TEXT', text: 'Chuyển mẹ tiền chợ' });
    expect(controller.getSnapshot().confirmation).toBeNull();
    next({ ...transfer, version: 2 });
    await controller.send({ type: 'TEXT', text: '500k' });
    expect(controller.getSnapshot().confirmation?.version).toBe(2);
  });

  it('keeps transfer editing on the business screen when validation needs correction', async () => {
    const { controller, next } = setup();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    const edit = { type: 'ACTION' as const, action: { draft_id: 'd1', version: 1, changes: { account_no: '0012340000' } } };
    next({ ...transfer, version: 2, status: 'PENDING_INPUT', beneficiary_name: null, missing_fields: ['beneficiary_name'] });
    await controller.send(edit);
    expect(controller.getSnapshot().confirmation?.version).toBe(2);
    expect(controller.getSnapshot().confirmation?.status).toBe('PENDING_INPUT');
    next({ ...transfer, version: 3 });
    await controller.send({ ...edit, action: { ...edit.action, version: 2 } });
    expect(controller.getSnapshot().confirmation?.version).toBe(3);
  });

  it('keeps an already open transfer screen when a failed edit preserves its draft', async () => {
    const { controller } = setup();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    await controller.send({ type: 'ACTION', action: { draft_id: 'd1', version: 1, changes: { amount: 600000 } } });
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
  });

  it('hands off an exact retry once after the first response was lost', async () => {
    const { api, controller } = setup();
    const original = api.post;
    let calls = 0;
    api.post = async (...args) => {
      if (++calls === 1) throw new Error('response lost');
      return original(...args);
    };
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    const clientId = controller.getSnapshot().pending?.payload.client_msg_id;
    expect(controller.getSnapshot().confirmation).toBeNull();
    await controller.retry();
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
    expect(
      controller.getSnapshot().messages.filter((m) => m.client_msg_id === clientId),
    ).toHaveLength(1);
  });

  it('hands off recovered responses and resets the once-only guard on a new session', async () => {
    const { controller } = setup();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    controller.returnToChat();
    await controller.close();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
  });
});
