import { ApiError } from './client.ts'
import type { createApiClient } from './client.ts'
import { customerSources, customerTypes } from '../data/customerImport.ts'

interface CrmCustomer {
  id: string
  name: string
  customerType: keyof typeof customerTypes
  source: keyof typeof customerSources
  sourceCustomerId: string
  createdAt: string
}

interface CrmCustomerPage {
  items: CrmCustomer[]
  nextCursor: string | null
}

function record(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value)
}

export function parseCrmCustomerPage(data: unknown): CrmCustomerPage {
  const invalid = () => new ApiError('客户档案格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  if (!record(data) || !Array.isArray(data.items) ||
    (data.nextCursor !== null && (typeof data.nextCursor !== 'string' || !data.nextCursor))) throw invalid()
  const items = data.items.map((row: unknown): CrmCustomer => {
    if (!record(row)) throw invalid()
    const { id, name, customerType, source, sourceCustomerId, createdAt } = row
    if (typeof id !== 'string' || !id || typeof name !== 'string' ||
      typeof customerType !== 'string' || !Object.hasOwn(customerTypes, customerType) ||
      typeof source !== 'string' || !Object.hasOwn(customerSources, source) ||
      typeof sourceCustomerId !== 'string' || typeof createdAt !== 'string' || !Number.isFinite(Date.parse(createdAt))) throw invalid()
    return { id, name, customerType: customerType as keyof typeof customerTypes, source: source as keyof typeof customerSources, sourceCustomerId, createdAt }
  })
  if (new Set(items.map(item => item.id)).size !== items.length) throw invalid()
  return { items, nextCursor: data.nextCursor }
}

export async function readCrmCustomers(client: ReturnType<typeof createApiClient>, keyword: string, cursor: string | null, signal: AbortSignal) {
  const params = new URLSearchParams({ limit: '20' })
  if (keyword) params.set('keyword', keyword)
  if (cursor) params.set('cursor', cursor)
  const page = parseCrmCustomerPage(await client.request<unknown>(`/crm/customers?${params}`, { signal }))
  if (page.nextCursor !== null && page.nextCursor === cursor) throw new ApiError('客户档案分页异常，请刷新后重试。', 200, 'INVALID_RESPONSE')
  return page
}
