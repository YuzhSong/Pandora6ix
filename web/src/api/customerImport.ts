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
