import { describe, expect, it, vi } from 'vitest';
import { createRemoteAuth } from '../remote-auth';

const jwt = (expires: number) =>
  `header.${btoa(JSON.stringify({ sub: 'demo-001', exp: expires }))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')}.test-signature`;
describe('server-side remote demo authentication', () => {
  it('checks access with passcode, then gets a token using only the fake customer ID', async () => {
    const now = 1700000000000;
    const token = jwt(now / 1000 + 3600);
    const fetcher = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ access_token: token, expires_in: 3600 }), { status: 200 }),
      );
    const auth = createRemoteAuth({
      chatUrl: 'https://chat.example',
      passcode: 'test-passcode',
      identityUrl: 'https://identity.example/mock/identity/v1/token',
      customerId: 'demo-001',
      fetch: fetcher,
      now: () => now,
    });
    expect(await auth.getToken()).toBe(token);
    expect(fetcher.mock.calls[0][0]).toBe('https://chat.example/demo/v1/access');
    expect(fetcher.mock.calls[0][1]?.headers).toEqual({ 'x-demo-passcode': 'test-passcode' });
    expect(fetcher.mock.calls[1][1]?.headers).toEqual({ 'Content-Type': 'application/json' });
    expect(JSON.parse(fetcher.mock.calls[1][1]?.body as string)).toEqual({
      customer_id: 'demo-001',
    });
    expect(await auth.getToken()).toBe(token);
    expect(fetcher).toHaveBeenCalledTimes(2);
  });
  it('reuses one in-flight login and renews before expiry without replaying Chat requests', async () => {
    let now = 1700000000000;
    let calls = 0;
    const fetcher = vi.fn<typeof fetch>(async (input) => {
      if (String(input).endsWith('/access')) return new Response(null, { status: 204 });
      calls++;
      return new Response(
        JSON.stringify({ access_token: jwt(now / 1000 + 3600), expires_in: 3600 }),
        { status: 200 },
      );
    });
    const auth = createRemoteAuth({
      chatUrl: 'https://chat.example',
      identityUrl: 'https://identity.example/token',
      fetch: fetcher,
      now: () => now,
    });
    const initial = await Promise.all([auth.getToken(), auth.getToken(), auth.getToken()]);
    expect(new Set(initial).size).toBe(1);
    expect(calls).toBe(1);
    now += 3590_000;
    expect(await auth.getToken()).not.toBe(initial[0]);
    expect(calls).toBe(2);
    expect(fetcher.mock.calls.every(([url]) => !String(url).includes('/chats'))).toBe(true);
  });
  it('does not call identity when access fails and reports expired static tokens without a login endpoint', async () => {
    const deny = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 403 }));
    await expect(
      createRemoteAuth({
        chatUrl: 'https://chat.example',
        identityUrl: 'https://identity.example/token',
        fetch: deny,
      }).getToken(),
    ).rejects.toMatchObject({ code: 'REMOTE_ACCESS_DENIED', status: 403 });
    expect(deny).toHaveBeenCalledTimes(1);
    const allow = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
    await expect(
      createRemoteAuth({
        chatUrl: 'https://chat.example',
        staticToken: jwt(100),
        fetch: allow,
      }).getToken(),
    ).rejects.toMatchObject({ code: 'REMOTE_TOKEN_EXPIRED', status: 401 });
  });
});

