import type { IconName } from '../components/Icon.tsx'

export const crmNavigation: { id: string; label: string; icon: IconName }[] = [
  { id: 'crm-customers', label: '客户列表', icon: 'people' },
  { id: 'crm-orders', label: '订单记录', icon: 'layers' },
]
