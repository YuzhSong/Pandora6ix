import { csvRows } from './csvRows.ts'
import type { CsvRecord } from './csvRows.ts'

const requiredHeaders = ['客户名称', '客户类型', '来源', '来源客户编号']
export const customerImportHeaders = [...requiredHeaders, '联系人', '联系电话', '电子邮箱', '会员编号', '会员等级', '会员状态', '会员到期日']
export const customerTypes = { PERSONAL: '个人', ENTERPRISE: '企业' } as const
export const customerSources = { MALL: '线上商城', TICKETING: '票务', OFFLINE: '线下活动', OTHER: '其他' } as const
export const membershipStatuses = { ACTIVE: '有效', EXPIRED: '已过期', SUSPENDED: '已暂停' } as const
export const customerImportMaxBytes = 1_000_000
export const customerImportMaxRows = 100

export interface CustomerImportRow {
  rowNumber: number
  name: string
  customerType: keyof typeof customerTypes
  source: keyof typeof customerSources
  sourceCustomerId: string
  ownerUserId?: string
  details?: CustomerProfileDetails
}

export interface CustomerProfileDetails {
  mallRecords?: Record<string, string>[]
  contactName?: string
  phone?: string
  email?: string
  membershipNumber?: string
  membershipTier?: string
  membershipStatus?: keyof typeof membershipStatuses
  membershipExpiresOn?: string
}

export interface CustomerImportRecord extends CsvRecord {
  mallRecords?: Record<string, string>[]
  columnMismatch?: boolean
  generatedSourceId?: string
}

export interface CustomerImportPreviewRow extends CustomerImportRecord {
  error?: string
  command?: CustomerImportRow
}

export function customerImportTemplate() {
  return customerImportHeaders.join(',') + '\r\n'
}

export function customerImportDraftRow(rowNumber: number, cells = customerImportHeaders.map(() => '')): CustomerImportRecord {
  const random = crypto.getRandomValues(new Uint8Array(12))
  const generatedSourceId = 'CRM-' + Array.from(random, byte => byte.toString(16).padStart(2, '0')).join('').toUpperCase()
  return { rowNumber, cells, generatedSourceId }
}

export function customerImportBlankRows() {
  return [2,3,4].map(rowNumber=>customerImportDraftRow(rowNumber))
}

export function previewDemoCustomers(): CustomerImportPreviewRow[] {
  const examples = [
    ['【演示】商城会员小林', '个人', '线上商城', 'DEMO-MALL-001', '小林', '', 'mall@example.test', 'DEMO-MEMBER-001', '金卡会员', '有效', '2027-12-31'],
    ['【演示】演出票务年卡会员小周', '个人', '票务', 'DEMO-TICKET-001', '小周', '', 'ticket@example.test', 'DEMO-ANNUAL-001', '演出年卡', '有效', '2027-06-30'],
    ['【演示】星禾文化工作室', '企业', '线下活动', 'DEMO-SALON-001', '陈经理', '', 'salon@example.test', '', '', '', ''],
  ]
  return validateCustomerImportRows(examples.map((cells, index) => customerImportDraftRow(index + 2, cells)))
}

function optionCode<T extends string>(options: Record<T, string>, value: string) {
  return (Object.keys(options) as T[]).find(code => code === value || options[code] === value)
}

export function previewCustomerImport(text: string): CustomerImportPreviewRow[] {
  const [header, ...records] = csvRows(text)
  const columns = header?.cells.map(cell => cell.trim()) ?? []
  if (requiredHeaders.some((name, index) => columns[index] !== name) ||
    new Set(columns).size !== columns.length || columns.some(name => !customerImportHeaders.includes(name))) {
    throw new Error('表头不匹配，请使用客户资料 CSV 模板。')
  }
  if (!records.length || records.length > customerImportMaxRows) throw new Error(`每批需要 1–${customerImportMaxRows} 条客户资料。`)
  return validateCustomerImportRows(records.map(({ rowNumber, cells }) => ({
    ...customerImportDraftRow(rowNumber, customerImportHeaders.map(name => cells[columns.indexOf(name)] ?? '')),
    columnMismatch: cells.length < 3 || cells.length > columns.length,
  })))
}

export function customerImportSourceKey(cells: string[], generatedSourceId = '') {
  const source = optionCode(customerSources, cells[2]?.trim() ?? '')
  return source + ':' + (cells[3]?.trim().toUpperCase() || generatedSourceId)
}

export function isCustomerMembershipDate(value: string) {
  if (!/^(?!0000)\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = new Date(value + 'T00:00:00Z')
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value
}

export function validateCustomerImportRows(records: CustomerImportRecord[]): CustomerImportPreviewRow[] {
  const seen = new Set<string>()
  return records.map(({ rowNumber, cells, columnMismatch, generatedSourceId, mallRecords }) => {
    const preview = { rowNumber, cells, columnMismatch, generatedSourceId, mallRecords }
    const trimmed = cells.map(cell => cell.trim())
    const [name, type, sourceLabel, suppliedId, contactName, phone, email, membershipNumber, membershipTier, status, membershipExpiresOn] = trimmed
    if (columnMismatch || (cells.length !== requiredHeaders.length && cells.length !== customerImportHeaders.length)) return { ...preview, error: '列数与模板表头不匹配。' }
    if (generatedSourceId && !trimmed.some(Boolean)) return preview
    if (!name || name.length > 128) return { ...preview, error: '客户名称须为 1–128 个字符。' }
    const customerType = optionCode(customerTypes, type)
    if (!customerType) return { ...preview, error: '客户类型须为个人或企业。' }
    const source = optionCode(customerSources, sourceLabel)
    if (!source) return { ...preview, error: '来源须为线上商城、票务、线下活动或其他。' }
    const sourceId = suppliedId || generatedSourceId || ''
    if (!/^[A-Za-z0-9._-]{1,128}$/.test(sourceId)) return { ...preview, error: '来源客户编号须包含 1–128 位字母、数字、点、横线或下划线。' }
    if (contactName?.length > 128 || membershipNumber?.length > 128 || membershipTier?.length > 128) return { ...preview, error: '联系人、会员编号和会员等级各最多 128 字符。' }
    if (phone && (!/^\+?[0-9 ()-]{6,32}$/.test(phone) || phone.replace(/\D/g, '').length < 6)) return { ...preview, error: '联系电话格式不正确。' }
    if (email && (email.length > 254 || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email))) return { ...preview, error: '电子邮箱格式不正确。' }
    const membershipStatus = status ? optionCode(membershipStatuses, status) : undefined
    if (status && !membershipStatus) return { ...preview, error: '会员状态须为有效、已过期或已暂停。' }
    if (membershipExpiresOn && !isCustomerMembershipDate(membershipExpiresOn)) {
      return { ...preview, error: '会员到期日无效，请重新选择或清空。' }
    }
    const sourceCustomerId = sourceId.toUpperCase()
    const key = source + ':' + sourceCustomerId
    if (seen.has(key)) return { ...preview, error: '该来源的客户编号在本批次中重复。' }
    seen.add(key)
    const details = { ...(mallRecords ? { mallRecords } : {}), contactName: contactName || undefined, phone: phone || undefined, email: email || undefined,
      membershipNumber: membershipNumber || undefined, membershipTier: membershipTier || undefined, membershipStatus,
      membershipExpiresOn: membershipExpiresOn || undefined }
    const command = { rowNumber, name, customerType, source, sourceCustomerId }
    return { ...preview, command: Object.values(details).some(Boolean) ? { ...command, details } : command }
  })
}
