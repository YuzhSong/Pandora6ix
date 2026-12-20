import { ApiError } from './client.ts'
import type { createApiClient } from './client.ts'
import { customerSources, customerTypes } from '../data/customerImport.ts'
import type { CustomerImportRow } from '../data/customerImport.ts'

interface CrmCustomer {
  id: string
  name: string
  customerType: keyof typeof customerTypes
  source: keyof typeof customerSources
  sourceCustomerId: string
  mallUserId?: string | null
  createdAt: string
  departmentId?: string | null
  orgUnitId?: string | null
  ownerName?: string | null
  isMember?: boolean | null
  membershipTier?: string | null
  membershipExpiresOn?: string | null
}

interface CrmCustomerPage {
  items: CrmCustomer[]
  nextCursor: string | null
  totalCount?: number
  totalPages?: number
  membershipTiers?: string[]
}

export interface CustomerFilters { customerType: string; source: string; membershipTier: string; membershipExpiry: string; assignment: string }
export const emptyCustomerFilters: CustomerFilters = {customerType:'',source:'',membershipTier:'',membershipExpiry:'',assignment:''}

export const crmDetailFields = {
  contactName: '联系人',
  phone: '联系电话',
  email: '电子邮箱',
  membershipNumber: '会员编号',
  isMember: '是否为会员',
  membershipExpiresOn: '会员到期日',
} as const

export type CrmDetails = Record<Exclude<keyof typeof crmDetailFields, 'isMember'>, string | null> & {isMember: boolean | null}
export const unassignedCrmDepartment = 'unassigned'

function record(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value)
}

export function parseCrmCustomerPage(data: unknown): CrmCustomerPage {
  const invalid = () => new ApiError('客户档案格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  if (!record(data) || !Array.isArray(data.items) ||
    (data.nextCursor !== null && (typeof data.nextCursor !== 'string' || !data.nextCursor))) throw invalid()
  for (const key of ['totalCount','totalPages']) if (data[key] !== undefined &&
    (typeof data[key] !== 'number' || !Number.isSafeInteger(data[key]) || data[key] < (key==='totalPages'?1:0))) throw invalid()
  const items = data.items.map((row: unknown): CrmCustomer => {
    if (!record(row)) throw invalid()
    const { id, name, customerType, source, sourceCustomerId, mallUserId, createdAt, departmentId, orgUnitId, ownerName, isMember, membershipTier, membershipExpiresOn } = row
    if (mallUserId != null && typeof mallUserId !== 'string') throw invalid()
    if (isMember != null && typeof isMember !== 'boolean') throw invalid()
    if ((membershipTier != null && typeof membershipTier !== 'string') || (membershipExpiresOn != null && typeof membershipExpiresOn !== 'string')) throw invalid()
    if (typeof id !== 'string' || !id || typeof name !== 'string' ||
      typeof customerType !== 'string' || !Object.hasOwn(customerTypes, customerType) ||
      typeof source !== 'string' || !Object.hasOwn(customerSources, source) ||
      typeof sourceCustomerId !== 'string' || typeof createdAt !== 'string' || !Number.isFinite(Date.parse(createdAt)) ||
      (departmentId != null && (typeof departmentId !== 'string' || !departmentId)) ||
      (orgUnitId != null && (typeof orgUnitId !== 'string' || !orgUnitId)) ||
      (ownerName != null && typeof ownerName !== 'string')) throw invalid()
    return { id, name, customerType: customerType as keyof typeof customerTypes, source: source as keyof typeof customerSources,
      sourceCustomerId, ...(mallUserId !== undefined ? { mallUserId } : {}), createdAt, ...(departmentId !== undefined ? { departmentId } : {}),
      ...(orgUnitId !== undefined ? { orgUnitId } : {}), ...(ownerName !== undefined ? { ownerName } : {}),
      ...(isMember !== undefined ? {isMember} : {}), ...(membershipTier !== undefined ? {membershipTier} : {}), ...(membershipExpiresOn !== undefined ? {membershipExpiresOn} : {}) }
  })
  if (new Set(items.map(item => item.id)).size !== items.length) throw invalid()
  if (data.membershipTiers !== undefined && (!Array.isArray(data.membershipTiers) || data.membershipTiers.some(value=>typeof value !== 'string'))) throw invalid()
  return { items, nextCursor: data.nextCursor, ...(data.totalCount !== undefined ? {totalCount:data.totalCount as number} : {}), ...(data.totalPages !== undefined ? {totalPages:data.totalPages as number} : {}), ...(data.membershipTiers !== undefined ? {membershipTiers: data.membershipTiers as string[]} : {}) }
}

export async function readCrmCustomers(client: ReturnType<typeof createApiClient>, keyword: string, cursor: string | null, signal: AbortSignal, group?: string | { orgUnitId: string }, filters?: CustomerFilters) {
  const params = new URLSearchParams({ limit: '10' })
  if (keyword) params.set('keyword', keyword)
  if (cursor) params.set('cursor', cursor)
  if (filters) Object.entries(filters).forEach(([key,value])=>{if(value)params.set(key,value)})
  if (typeof group === 'string' && group) params.set('departmentId', group)
  if (typeof group === 'object') params.set('orgUnitId', group.orgUnitId)
  const page = parseCrmCustomerPage(await client.request<unknown>(`/crm/customers?${params}`, { signal }))
  if (page.nextCursor !== null && page.nextCursor === cursor) throw new ApiError('客户档案分页异常，请刷新后重试。', 200, 'INVALID_RESPONSE')
  if (typeof group === 'string' && group && page.items.some(item => (item.departmentId ?? unassignedCrmDepartment) !== group)) {
    throw new ApiError('客户档案的部门分组与请求不符。', 200, 'INVALID_RESPONSE')
  }
  if (typeof group === 'object' && page.items.some(item => item.orgUnitId !== (group.orgUnitId === 'unassigned' ? null : group.orgUnitId))) {
    throw new ApiError('客户档案的组织分组与请求不符。', 200, 'INVALID_RESPONSE')
  }
  return page
}

export async function createCrmCustomer(client: ReturnType<typeof createApiClient>, command: Omit<CustomerImportRow, 'rowNumber'> & { departmentId?: string }) {
  const result = await client.request<unknown>('/crm/customers', { method: 'POST', body: command })
  if (!record(result) || typeof result.id !== 'string' || !result.id || (command.departmentId && result.departmentId !== command.departmentId) ||
    (command.ownerUserId && result.ownerUserId !== command.ownerUserId)) {
    throw new ApiError('客户创建结果格式不符合接口约定。', 201, 'INVALID_RESPONSE')
  }
  return result.id
}

export async function readCrmDetails(client: ReturnType<typeof createApiClient>, id: string, signal: AbortSignal) {
  const result = await client.request<unknown>(`/crm/customers/${encodeURIComponent(id)}`, { signal })
  if (!record(result) || !record(result.details)) throw new ApiError('客户详情格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  const { departmentId, ownerUserId, ownerName, version } = result
  if ((departmentId != null && (typeof departmentId !== 'string' || !departmentId)) ||
    (ownerUserId != null && typeof ownerUserId !== 'string') || (ownerName != null && typeof ownerName !== 'string') ||
    typeof version !== 'number' || !Number.isSafeInteger(version) || version < 0) {
    throw new ApiError('客户详情格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  }
  const keys = Object.keys(crmDetailFields) as (keyof CrmDetails)[]
  const details = result.details
  if (keys.some(key => details[key] != null && typeof details[key] !== (key==='isMember'?'boolean':'string'))) {
    throw new ApiError('客户详情格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  }
  return { version, departmentId: departmentId ?? null, ownerUserId: ownerUserId ?? null, ownerName: ownerName ?? null,
    visibleFields: Array.isArray(result.visibleFields) && result.visibleFields.every(item => typeof item === 'string') ? result.visibleFields as string[] : [],
    serviceInstruction: typeof result.serviceInstruction === 'string' ? result.serviceInstruction : '',
    ownerExpiresAt: typeof result.ownerExpiresAt === 'string' ? result.ownerExpiresAt : null,
    mallRecords: Array.isArray(details.mallRecords) ? details.mallRecords as Record<string, string>[] : [],
    details: Object.fromEntries(keys.map(key => [key, details[key] ?? null])) as CrmDetails }
}

export interface CrmContactEntry {
  userId: string
  visibleFields: string[]
  serviceInstruction: string
  /** ISO instant; must be in the future. */
  ownerExpiresAt: string
}

export interface CrmContactsView {
  items: CrmContactEntry[]
  version: number
}

function parseContactsView(data: unknown): CrmContactsView {
  const invalid = () => new ApiError('联系人分配结果格式不符合接口约定。', 200, 'INVALID_RESPONSE')
  if (!record(data) || !Array.isArray(data.items) || typeof data.version !== 'number'
      || !Number.isSafeInteger(data.version) || data.version < 0) throw invalid()
  const items = data.items.map((item: unknown): CrmContactEntry => {
    if (!record(item) || typeof item.userId !== 'string' || !item.userId
        || typeof item.serviceInstruction !== 'string' || typeof item.ownerExpiresAt !== 'string'
        || !Array.isArray(item.visibleFields) || item.visibleFields.some(field => typeof field !== 'string')) throw invalid()
    return { userId: item.userId, serviceInstruction: item.serviceInstruction,
      ownerExpiresAt: item.ownerExpiresAt, visibleFields: item.visibleFields as string[] }
  })
  return { items, version: data.version }
}

export async function readCrmContacts(client: ReturnType<typeof createApiClient>, id: string, signal?: AbortSignal) {
  return parseContactsView(await client.request<unknown>(`/crm/customers/${encodeURIComponent(id)}/contacts`, { signal }))
}

/** Full replacement: submit existing contacts plus the new ones; an empty list revokes all. */
export async function changeCrmContacts(client: ReturnType<typeof createApiClient>, id: string, expectedVersion: number, contacts: CrmContactEntry[]) {
  const result = await client.request<unknown>(`/crm/customers/${encodeURIComponent(id)}/contacts`, {
    method: 'PATCH', body: { expectedVersion, contacts },
  })
  if (!record(result) || result.id !== id || result.version !== expectedVersion + 1) {
    throw new ApiError('联系人分配结果无法确认，请刷新客户资料核对。', 200, 'INVALID_RESPONSE')
  }
}

export async function changeCrmOwner(client: ReturnType<typeof createApiClient>, id: string, ownerUserId: string | null, expectedVersion: number, visibleFields: string[] = [], serviceInstruction = '', ownerExpiresAt: string | null = null) {
  const result = await client.request<unknown>(`/crm/customers/${encodeURIComponent(id)}/owner`, {
    method: 'PATCH', body: { ownerUserId, expectedVersion, visibleFields, serviceInstruction, ownerExpiresAt },
  })
  if (!record(result) || result.id !== id || result.ownerUserId !== ownerUserId || result.version !== expectedVersion + 1) {
    throw new ApiError('联系人保存结果无法确认，请刷新客户资料核对。', 200, 'INVALID_RESPONSE')
  }
}

export async function changeCrmDepartment(client: ReturnType<typeof createApiClient>, id: string, departmentId: string | null, expectedVersion: number) {
  const result = await client.request<unknown>(`/crm/customers/${encodeURIComponent(id)}/department`, {
    method: 'PATCH', body: { departmentId, expectedVersion },
  })
  if (!record(result) || result.id !== id || result.departmentId !== departmentId || result.version !== expectedVersion + 1) {
    throw new ApiError('部门归属的保存结果无法确认，请刷新客户档案核对。', 200, 'INVALID_RESPONSE')
  }
}
