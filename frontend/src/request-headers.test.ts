import { expect, it } from 'vitest';
import { demoRequestHeaders } from './request-headers';

it('keeps device identity while refreshing transport metadata for retry', () => {
  const first = demoRequestHeaders('alice');
  const retry = demoRequestHeaders('alice');
  expect(first['X-DeviceId']).toBe(retry['X-DeviceId']);
  expect(first['X-Nonce']).not.toBe(retry['X-Nonce']);
  expect(first['X-TraceId']).not.toBe(retry['X-TraceId']);
  expect(first).not.toHaveProperty('X-Forwarded-For');
  expect(first).not.toHaveProperty('User-Agent');
});
