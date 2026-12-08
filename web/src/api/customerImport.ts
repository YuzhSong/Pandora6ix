import { ApiError } from './client.ts'
import { apiClient } from './config.ts'
import type { CustomerImportRow } from '../data/customerImport.ts'

interface CustomerImportReceipt { batchId: string; importedCount: number }

export async function importCustomers(rows: CustomerImportRow[]): Promise<CustomerImportReceipt> {
  const result = await apiClient.request<Partial<CustomerImportReceipt> | null>('/admin/crm/customer-imports', {
    method: 'POST',
    body: { rows },
  })
  if (!result || typeof result.batchId !== 'string' || !result.batchId || result.importedCount !== rows.length) {
    throw new ApiError('无法确认导入结果，请在系统日志中核实后再提交。', 200, 'INVALID_RESPONSE')
  }
  return { batchId: result.batchId, importedCount: result.importedCount }
}

export function customerImportRowErrors(reason: unknown): Map<number, string> {
  const rows = new Map<number, string>()
  if (!(reason instanceof ApiError)) return rows
  for (const fieldError of reason.fieldErrors) {
    if (!fieldError || typeof fieldError !== 'object') continue
    const { rowNumber, message } = fieldError as { rowNumber?: unknown; message?: unknown }
    if (typeof rowNumber === 'number' && Number.isSafeInteger(rowNumber) && typeof message === 'string') {
      rows.set(rowNumber, message)
    }
  }
  return rows
}

export async function confirmCustomerDuplicates(rows:CustomerImportRow[]):Promise<boolean>{
  const result=await apiClient.request<{matches:{rowNumber:number;customerId:string;name:string}[]}>('/admin/crm/customer-imports/check',{method:'POST',body:{rows}})
  if(!Array.isArray(result.matches))throw new ApiError('重复检查结果无效。',200,'INVALID_RESPONSE')
  if(!result.matches.length)return true
  const names=[...new Set(result.matches.map(item=>item.name))].slice(0,8).join('、')
  return window.confirm(`发现可能重复的客户：${names}。请核对姓名、电话或会员编号。继续将新建档案，不会合并或覆盖原客户。是否继续？`)
}
