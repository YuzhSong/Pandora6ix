import { apiClient } from './config.ts'
import type { MallOrderRow } from '../data/mallOrderWorkbook.ts'

export interface MallPeriod {
  id: string
  startsOn: string
  endsOn: string
  active: boolean
  spending: string
  savings: string
  missingSavingsCount: number
  orderCount: number
}

export interface MallMembership {
  mallUserId: string | null
  periods: MallPeriod[]
}

export interface MallOrder {
  id: string
  customerId: string
  customerName: string
  mallUserId: string | null
  orderedAt: string | null
  counted: boolean
  orderRecord: Record<string, string>
}

export interface MallImportResult {
  rowNumber: number
  mallUserId: string
  memberName: string
  customerName: string | null
  customerId: string | null
  orderId: string | null
  orderNumber: string
  product: string
  orderedAt: string
  amount: string
  savings: string | null
  periodStart: string | null
  periodEnd: string | null
  status: 'READY' | 'IMPORTED' | 'DUPLICATE' | 'ERROR'
  message: string
}

export interface MallImportReceipt {
  submitted: boolean
  batchId: string | null
  ready: number
  imported: number
  duplicates: number
  errors: number
  rows: MallImportResult[]
}

export const mallOrdersPath = '/admin/crm/mall-orders'
export const mallCustomerPath = (id: string) =>
  `/admin/crm/customers/${encodeURIComponent(id)}/mall-membership`

export function processMallOrders(rows: MallOrderRow[], submit = false) {
  return apiClient.request<MallImportReceipt>(`${mallOrdersPath}/${submit ? 'import' : 'preview'}`, {
    method: 'POST', body: { rows },
  })
}
