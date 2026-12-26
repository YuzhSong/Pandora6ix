import { useEffect, useState } from 'react'
import { apiClient } from './config.ts'
import { errorMessage } from './feedback.ts'
import type { Person } from '../data/types.ts'
import { ApiError } from './client.ts'

export type ServicePerson = Pick<Person, 'id' | 'displayName' | 'loginName'> & Partial<Pick<Person, 'status' | 'employmentStatus'>>
export interface ServiceContext { canManage: boolean; canAssignCustomer: boolean; collections: string[]; executorUserId: string | null; people: ServicePerson[]; nextContactAt: string | null }
export interface ServiceProfile { orderRecords?: Record<string,string>[]; id: string; name: string; mallUserId?: string | null; version?: number; source?: string; sourceCustomerId?: string; ownerUserId?: string | null; ownerName?: string | null; ownerExpiresAt?: string | null; visibleFields?: string[]; serviceInstruction?: string; details: Record<string, string | boolean | null | Record<string,string>[]> }
export interface ServiceRecord { id: string; customerId: string; occurredAt?: string; occurredOn?: string; createdAt: string; executorUserId?: string; executorName?: string; recorderUserId?: string; recorderName?: string; method?: string; location?: string; content?: string; feedback?: string; outcome?: string; nextContactAt?: string; activityId?: string; activityType?: string; title?: string; note?: string; kind?: string; status?: string; version?: number; entitlementId?: string; result?: string; enabled?: boolean; dueAt?:string; instruction?:string; completedFollowupId?:string }
export interface TimelineRecord { id: string; type: string; recordId: string; occurredAt: string; createdAt: string; title: string; note: string | null; executorName: string | null }
export interface ServicePage<T> { items: T[]; nextCursor: string | null }
export const servicePath = (id: string, suffix = '') => `/crm/customers/${encodeURIComponent(id)}${suffix}`
export function notifyServiceAccessDenied(path: string, error: unknown) {
  if (error instanceof ApiError && (error.status === 403 || error.status === 404)) {
    const customerId = path.match(/\/crm\/customers\/([^/?]+)/)?.[1]
    if (customerId) window.dispatchEvent(new CustomEvent('customer-service-access-denied',{detail:customerId}))
  }
}
export function useServiceQuery<T>(path: string | null, revision: unknown = 0): {data?:T;error?:string} {
  const [result,setResult] = useState<{path:string;revision:unknown;data?:T;error?:string}>()
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    void apiClient.request<T>(path,{signal:controller.signal}).then(data => {
      if (!controller.signal.aborted) setResult({path,revision,data})
    }).catch(error => { if (!controller.signal.aborted) { setResult({path,revision,error:errorMessage(error)}); notifyServiceAccessDenied(path,error) } })
    return () => controller.abort()
  },[path,revision])
  return result?.path === path && result.revision === revision ? result : {}
}
export function serviceTime(value: string | null | undefined) {
  if (!value) return '未记录'
  const date = new Date(value)
  return Number.isFinite(date.getTime()) ? new Intl.DateTimeFormat('zh-CN',{timeZone:'Asia/Shanghai',dateStyle:'medium',timeStyle:'short'}).format(date) : value
}
export function localInputTime(date = new Date()) {
  return new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hour12:false}).format(date).replace(' ','T')
}
export const serviceMethods: Record<string,string> = { PHONE:'电话', WECHAT:'微信', IN_PERSON:'当面沟通', EMAIL:'邮件', OTHER:'其他' }
export const recordTypes: Record<string,string> = { FOLLOWUP:'客户跟进', ACTIVITY:'活动记录', SERVICE:'权益服务', ORDER:'商城订单' }
