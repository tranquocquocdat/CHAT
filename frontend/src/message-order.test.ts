import { expect, it } from 'vitest';
import { compareMessages } from './message-order';
import type { ChatMessage } from './types';

it('orders equal timestamps by ID and orders different ISO representations by instant', () => {
  const message = (messageId: string, createdAt: string): ChatMessage => ({
    messageId, createdAt, role: 'SAMI', draft: null,
  });
  const time = '2026-11-30T00:00:00Z';
  expect([message('b', time), message('a', time)].sort(compareMessages).map(m => m.messageId))
    .toEqual(['a', 'b']);
  expect(compareMessages(message('a', time), message('b', '2026-11-30T00:00:00.001Z'))).toBeLessThan(0);
  expect(compareMessages(message('a', time), message('a', time))).toBe(0);
});
