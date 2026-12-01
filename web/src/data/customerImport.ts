import { csvRows } from './csvRows.ts'
import type { CsvRecord } from './csvRows.ts'

export const customerImportHeaders = ['客户名称', '客户类型', '来源', '来源客户编号']
export const customerTypes = { PERSONAL: '个人', ENTERPRISE: '企业' } as const
export const customerSources = { MALL: '线上商城', TICKETING: '票务', OFFLINE: '线下活动', OTHER: '其他' } as const
export const customerImportMaxBytes = 1_000_000

export interface CustomerImportRow {
  rowNumber: number
  name: string
  customerType: keyof typeof customerTypes
  source: keyof typeof customerSources
  sourceCustomerId: string
}

export interface CustomerImportPreviewRow {
  rowNumber: number
  cells: string[]
  error?: string
  command?: CustomerImportRow
}

export function customerImportTemplate() {
  return customerImportHeaders.join(',') + '\r\n'
}

function optionCode<T extends string>(options: Record<T, string>, value: string) {
  return (Object.keys(options) as T[]).find(code => code === value || options[code] === value)
}

export function previewCustomerImport(text: string): CustomerImportPreviewRow[] {
  const [header, ...records] = csvRows(text)
  if (!header || header.cells.length !== customerImportHeaders.length || customerImportHeaders.some((name, index) => header.cells[index].trim() !== name)) {
    throw new Error('表头不匹配，请使用客户资料 CSV 模板。')
  }
  if (!records.length || records.length > 100) throw new Error('每批需要 1–100 条客户资料。')
  return validateCustomerImportRows(records)
}

export function customerImportSourceKey(cells: string[]) {
  const source = optionCode(customerSources, cells[2]?.trim() ?? '')
  return source + ':' + (cells[3]?.trim().toUpperCase() ?? '')
}

export function validateCustomerImportRows(records: CsvRecord[]): CustomerImportPreviewRow[] {
  const seen = new Set<string>()
  return records.map(({ rowNumber, cells }) => {
    const preview = { rowNumber, cells }
    const [name, type, sourceLabel, sourceId] = cells.map(cell => cell.trim())
    if (cells.length !== customerImportHeaders.length) return { ...preview, error: '列数不匹配，应为 4 列。' }
    if (!name || name.length > 128) return { ...preview, error: '客户名称须为 1–128 个字符。' }
    const customerType = optionCode(customerTypes, type)
    if (!customerType) return { ...preview, error: '客户类型须为个人或企业。' }
    const source = optionCode(customerSources, sourceLabel)
    if (!source) return { ...preview, error: '来源须为线上商城、票务、线下活动或其他。' }
    if (!/^[A-Za-z0-9._-]{1,128}$/.test(sourceId)) return { ...preview, error: '来源客户编号须包含 1–128 位字母、数字、点、横线或下划线。' }
    const sourceCustomerId = sourceId.toUpperCase()
    const key = source + ':' + sourceCustomerId
    if (seen.has(key)) return { ...preview, error: '该来源的客户编号在文件中重复。' }
    seen.add(key)
    return { ...preview, command: { rowNumber, name, customerType, source, sourceCustomerId } }
  })
}
