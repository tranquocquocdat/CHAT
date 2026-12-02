import { LOCAL_ACCESS_TOKEN } from './local-access-token';
// Demo metadata only. A real app/gateway must supply its own token and signature.
let deviceId: string | undefined;
export function demoRequestHeaders(identity: string): Record<string, string> {
  deviceId ??= crypto.randomUUID();
  return {
    Authorization: `Bearer ${identity === 'alice' ? LOCAL_ACCESS_TOKEN : `demo-${identity}`}`,
    Signature: 'demo-not-signed',
    'X-RequestTime': new Date().toISOString(),
    'Content-Type': 'application/json',
    'X-DeviceId': deviceId,
    'X-TraceId': crypto.randomUUID(),
    'X-Nonce': crypto.randomUUID(),
    'X-AppVersion': '1.0.0-demo',
    'X-Device-Platform': 'WEB',
    'X-LanguageCode': 'vi',
  };
}
