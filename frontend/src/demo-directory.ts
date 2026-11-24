import type { SourceAccountOption } from './types';
export type DemoBank = {
  code: string;
  provider_code: string;
  name: string;
  description: string;
  supported: boolean;
};
export type DemoBeneficiary = {
  id: string;
  display_name: string;
  name: string;
  bank_code: string;
  bank_name: string;
  account_no: string;
};
export type DemoCatalog = {
  accounts?: SourceAccountOption[];
  dataset: 'sacompay' | 'legacy';
  banks: DemoBank[];
  beneficiaries: DemoBeneficiary[];
};

export async function loadDemoCatalog(identity: string, signal: AbortSignal): Promise<DemoCatalog> {
  const response = await fetch('/sami/v1/demo/catalog', {
    headers: { Authorization: `Bearer demo-${identity}` },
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
