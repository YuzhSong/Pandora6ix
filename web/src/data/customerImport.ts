import { csvRows } from './csvRows.ts'
import type { CsvRecord } from './csvRows.ts'

const requiredHeaders = ['客户名称', '来源', '来源客户编号']
export const customerImportHeaders = [...requiredHeaders, '联系人', '联系电话', '电子邮箱', '会员编号', '是否为会员', '会员到期日']
export const customerSources = { MALL: '线上商城', TICKETING: '票务', OFFLINE: '线下活动', OTHER: '其他' } as const
export const membershipStatuses = { true: '是', false: '否' } as const
export const customerImportMaxBytes = 1_000_000
export const customerImportMaxRows = 100

export interface CustomerImportRow {
  rowNumber: number
  name: string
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
  isMember?: boolean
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
    ['【演示】商城会员小林', '线上商城', 'DEMO-MALL-001', '小林', '13800000001', 'mall@example.test', 'DEMO-MEMBER-001', '是', '2027-12-31'],
    ['【演示】演出票务年卡会员小周', '票务', 'DEMO-TICKET-001', '小周', '13800000002', 'ticket@example.test', 'DEMO-ANNUAL-001', '是', '2027-06-30'],
    ['【演示】线下访客小陈', '线下活动', 'DEMO-SALON-001', '陈经理', '13800000003', 'salon@example.test', '', '否', ''],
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
    columnMismatch: cells.length < 2 || cells.length > columns.length,
  })))
}

export function customerImportSourceKey(cells: string[], generatedSourceId = '') {
  const source = optionCode(customerSources, cells[1]?.trim() ?? '')
  return source + ':' + (cells[2]?.trim().toUpperCase() || generatedSourceId)
}

export function isCustomerMembershipDate(value: string) {
  if (!/^(?!0000)\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = new Date(value + 'T00:00:00Z')
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value
}

export function validateCustomerImportRows(records: CustomerImportRecord[]): CustomerImportPreviewRow[] {
  const seen = new Set<string>()
  const phones = new Set<string>()
  const emails = new Set<string>()
  return records.map(({ rowNumber, cells, columnMismatch, generatedSourceId, mallRecords }) => {
    const preview = { rowNumber, cells, columnMismatch, generatedSourceId, mallRecords }
    const trimmed = cells.map(cell => cell.trim())
    const [name, sourceLabel, suppliedId, contactName, phone, email, membershipNumber, memberChoice, membershipExpiresOn] = trimmed
    if (columnMismatch || (cells.length !== requiredHeaders.length && cells.length !== customerImportHeaders.length)) return { ...preview, error: '列数与模板表头不匹配。' }
    if (generatedSourceId && !trimmed.some(Boolean)) return preview
    if (!name || name.length > 128) return { ...preview, error: '客户名称须为 1–128 个字符。' }
    const source = optionCode(customerSources, sourceLabel)
    if (!source) return { ...preview, error: '来源须为线上商城、票务、线下活动或其他。' }
    const sourceId = suppliedId || generatedSourceId || ''
    if (!/^[A-Za-z0-9._-]{1,128}$/.test(sourceId)) return { ...preview, error: '来源客户编号须包含 1–128 位字母、数字、点、横线或下划线。' }
    if (contactName?.length > 128 || membershipNumber?.length > 128) return { ...preview, error: '联系人和会员编号各最多 128 字符。' }
    if (!phone || !/^[0-9]{11}$/.test(phone)) return { ...preview, error: '联系电话须为 11 位数字。' }
    if (email && (email.length > 254 || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email))) return { ...preview, error: '电子邮箱格式不正确。' }
    const choice = memberChoice ? optionCode(membershipStatuses, memberChoice) : undefined
    if (memberChoice && !choice) return { ...preview, error: '是否为会员须为是或否。' }
    const isMember = choice ? choice === 'true' : !!(membershipNumber || membershipExpiresOn)
    if (isMember && membershipExpiresOn && !isCustomerMembershipDate(membershipExpiresOn)) {
      return { ...preview, error: '会员到期日无效，请重新选择或清空。' }
    }
    const sourceCustomerId = sourceId.toUpperCase()
    const key = source + ':' + sourceCustomerId
    const emailKey = email?.toLowerCase()
    const conflicts = []
    if (seen.has(key)) conflicts.push('该来源的客户编号')
    if (phones.has(phone)) conflicts.push('手机号')
    if (emailKey && emails.has(emailKey)) conflicts.push('邮箱')
    if (conflicts.length) return { ...preview, error: `${conflicts.join('、')}在本批次中重复。` }
    seen.add(key)
    phones.add(phone)
    if (emailKey) emails.add(emailKey)
    const details = { ...(mallRecords ? { mallRecords } : {}), contactName: contactName || undefined, phone: phone || undefined, email: email || undefined,
      membershipNumber: isMember ? membershipNumber || undefined : undefined, isMember,
      membershipExpiresOn: isMember ? membershipExpiresOn || undefined : undefined }
    const command = { rowNumber, name, source, sourceCustomerId }
    return { ...preview, command: Object.values(details).some(value => value !== undefined) ? { ...command, details } : command }
  })
}
