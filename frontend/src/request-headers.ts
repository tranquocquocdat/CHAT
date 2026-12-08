let deviceId: string | undefined;
export function demoRequestHeaders(_identity: string): Record<string, string> {
  deviceId ??= crypto.randomUUID();
  return {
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
