import type { SourceAccountOption } from './types';
import { demoRequestHeaders } from './request-headers';
export type DemoBank = {
  code: string;
  providerCode: string;
  name: string;
  description: string;
  supported: boolean;
};
export type DemoBeneficiary = {
  id: string;
  displayName: string;
  name: string;
  bankCode: string;
  bankName: string;
  accountNo: string;
};
export type DemoCatalog = {
  accounts?: SourceAccountOption[];
  dataset: 'sacompay' | 'legacy';
  banks: DemoBank[];
  beneficiaries: DemoBeneficiary[];
};

export async function loadDemoCatalog(identity: string, signal: AbortSignal): Promise<DemoCatalog> {
  const response = await fetch('/sami/v1/demo/catalog', {
    headers: demoRequestHeaders(identity),
    cache: 'no-store',
    signal,
  });
  if (!response.ok) throw new Error('Chưa tải được danh sách demo. Bạn vui lòng thử lại.');
  const data = (await response.json()) as DemoCatalog;
  if (!Array.isArray(data.banks) || !Array.isArray(data.beneficiaries))
    throw new Error('Danh sách demo trả về chưa hợp lệ.');
  return data;
}

export const directorySearch = (value: string) =>
  value.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/đ/g, 'd').trim();
