import { describe, expect, it, vi } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatController, type ChatApi } from './chat-state';
import { canConfirm, missingFieldHints } from './business-flow';
import { BusinessConfirmation } from './BusinessConfirmation';
import { DraftRequirements } from './DraftRequirements';
import type { ChatMessage, Draft, TaskDraft } from './types';

const transfer: Draft = {
  taskType: 'transfer.domestic',
  draftId: 'd1',
  version: 1,
  status: 'PENDING_CONFIRM',
  sourceAccount: { ref: 'source-demo', display: 'SacomPay 6789' },
  targetBank: { code: '970436', name: 'VCB' },
  targetAccount: '0012345678',
  beneficiaryName: 'OFFICIAL NAME',
  amount: 500000,
  transferContent: 'tien cho',
  missingFields: [],
};
const message = (draft: TaskDraft | null, sequence = 3): ChatMessage => ({
  messageId: `s${sequence}`,
  role: 'SAMI',
  createdAt: new Date(Date.UTC(2026, 10, 26) + sequence).toISOString(),
  text: 'Kiểm tra phiếu',
  draft,
});
function setup(initial: TaskDraft | null = null) {
  let next: TaskDraft = transfer;
  const api: ChatApi = {
    create: async () => ({ chatId: 'c1', messages: [message(initial, 1)] }),
    post: async () => ({ chatId: 'c1', messages: [message(next)] }),
    editDraft: async () => ({ chatId: 'c1', messages: [message(next)] }),
    history: async () => ({ items: [message(transfer, 0)], hasMore: false, nextCursor: null }),
    close: async () => {},
    syncTransactionResult: async () => { throw Error('Not configured in this test'); },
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
    expect(canConfirm({ ...transfer, targetAccount: null })).toBe(false);
    expect(canConfirm({ ...transfer, missingFields: ['amount'] })).toBe(false);
    expect(canConfirm({ ...transfer, amount: 0 })).toBe(false);
    expect(canConfirm({ ...transfer, amount: Infinity })).toBe(false);
    expect(canConfirm(null)).toBe(false);
    const topup: TaskDraft = {
      taskType: 'mobile.topup',
      draftId: 'p1',
      version: 2,
      status: 'PENDING_CONFIRM',
      missingFields: [],
      sourceAccount: transfer.sourceAccount,
      phoneNumber: '0981234567',
      providerCode: 'VIETTEL',
      providerName: 'Viettel',
      amount: 50000,
      fee: 0,
      totalAmount: 50000,
    };
    expect(canConfirm(topup)).toBe(true);
    expect(canConfirm({ ...topup, totalAmount: null })).toBe(false);
    expect(canConfirm({ ...topup, providerCode: null })).toBe(false);
  });

  it('explains all missing inputs without asking for an invented official name', () => {
    const draft = {
      ...transfer,
      missingFields: ['bank', 'accountNo', 'amount', 'beneficiaryName'],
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

  it('shows the compact transfer summary with editing behind a disclosure', () => {
    const html = renderToStaticMarkup(
      <BusinessConfirmation
        draft={transfer}
        onBack={() => {}}
        onEdit={() => {}}
        banks={[{ code: '970436', name: 'Vietcombank' }]}
        accounts={[{ ref: 'source-demo', display: 'SacomPay 6789', balance: 20000000 }]}
      />,
    );
    expect(html).toContain('Sửa người thụ hưởng hoặc số tiền');
    expect(html).toContain('transfer-summary');
    expect(html).toContain(transfer.targetAccount!);
    expect(html).not.toContain('business-edit-form');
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
    await controller.editDraft({ draftId: 'd1', version: 1, changes: { amount: 600000 } });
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
    next({ ...transfer, status: 'PENDING_INPUT', amount: null, missingFields: ['amount'] });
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
    const edit = { draftId: 'd1', version: 1, changes: { accountNo: '0012340000' } };
    next({ ...transfer, version: 2, status: 'PENDING_INPUT', beneficiaryName: null, missingFields: ['beneficiaryName'] });
    await controller.editDraft(edit);
    expect(controller.getSnapshot().confirmation?.version).toBe(2);
    expect(controller.getSnapshot().confirmation?.status).toBe('PENDING_INPUT');
    next({ ...transfer, version: 3 });
    await controller.editDraft({ ...edit, version: 2 });
    expect(controller.getSnapshot().confirmation?.version).toBe(3);
  });

  it('keeps an already open transfer screen when a failed edit preserves its draft', async () => {
    const { controller } = setup();
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    await controller.editDraft({ draftId: 'd1', version: 1, changes: { amount: 600000 } });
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
    const clientId = (controller.getSnapshot().pending?.payload as { clientMessageId: string })?.clientMessageId;
    expect(controller.getSnapshot().confirmation).toBeNull();
    await controller.retry();
    expect(controller.getSnapshot().confirmation).toEqual(transfer);
    expect(
      controller.getSnapshot().messages.filter((m) => m.messageId === clientId),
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


it('returns to chat after three seconds with a saved system receipt from the result API', async () => {
  vi.useFakeTimers();
  try {
    const { controller, api } = setup();
    const callback = vi.spyOn(api, 'syncTransactionResult').mockImplementation(async (_chat, _draft, payload) => ({ chatId:'c1', messages:[{ messageId:'saved-result',role:'TRANSFER_SYSTEM',createdAt:new Date().toISOString(),text:'Saved result',draft:null,transaction:{draftId:'d1',executedVersion:1,taskType:'transfer.domestic',transactionId:payload.transactionId,status:'SUCCEEDED',amount:500000,completedAt:null,simulated:true} }] }));
    api.post = async (_chat, payload) => ({ chatId: 'c1', messages: [
      {messageId:payload.clientMessageId,role:'USER',text:payload.text,createdAt:new Date().toISOString()},
      message(transfer),
    ] });
    await controller.open();
    await controller.send({type:'TEXT',text:'500k'});
    const running = controller.simulateTransaction();
    expect(controller.getSnapshot().simulating).toBe(true);
    await vi.advanceTimersByTimeAsync(2999);
    expect(controller.getSnapshot().confirmation).not.toBeNull();
    await vi.advanceTimersByTimeAsync(1);
    await running;
    expect(controller.getSnapshot().confirmation).toBeNull();
    const receipt = controller.getSnapshot().messages.at(-1);
    expect(receipt?.transaction?.status).toBe('SUCCEEDED');
    expect(receipt?.transaction?.simulated).toBe(true);
    expect(receipt?.draft).toBeNull();
    expect(callback).toHaveBeenCalledTimes(1);
    expect(receipt?.role).toBe('TRANSFER_SYSTEM');
  } finally { vi.useRealTimers(); }
});
