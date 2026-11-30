import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { Message } from './ChatPanel';
import type { TopupDraft } from './types';
const draft: TopupDraft = {
 taskType: 'mobile.topup', draftId: 'topup-1', version: 2,
 status: 'PENDING_INPUT', phoneNumber: null, providerCode: null,
 providerName: null, amount: null, fee: 0, totalAmount: null,
 sourceAccount: null, missingFields: ['phoneNumber', 'amount'],
};
describe('topup chat rendering', () => {
 it.each(['PENDING_INPUT', 'PENDING_CONFIRM'] as const)('renders %s without a draft card or input form', (status) => {
  const html = renderToStaticMarkup(<Message item={{
   messageId: 's1', role: 'SAMI', sequence: 1,
   createdAt: '2026-11-30T10:00:00Z', text: 'Sami', draft: {...draft, status},
  }} disabled={false} />);
  expect(html).toContain('Sami');
  expect(html).not.toContain('<form');
  expect(html).not.toContain('<input');
  expect(html).not.toContain('supplement-form');
 });
});

