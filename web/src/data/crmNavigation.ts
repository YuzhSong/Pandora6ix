import type { IconName } from '../components/Icon.tsx'

export const crmNavigation:{id:string;label:string;icon:IconName;section?:'timeline'|'followups'|'activities'|'entitlements'|'plans'|'orders'}[]=[
  {id:'crm-customers',label:'客户',icon:'people'},
  {id:'crm-timeline',label:'客户时间轴',icon:'chart',section:'timeline'},
  {id:'crm-plans',label:'联系安排',icon:'tasks',section:'plans'},
  {id:'crm-orders',label:'订单消费',icon:'layers',section:'orders'},
  {id:'crm-followups',label:'跟进记录',icon:'journal',section:'followups'},
  {id:'crm-activities',label:'活动服务',icon:'tasks',section:'activities'},
  {id:'crm-entitlements',label:'会员权益',icon:'tags',section:'entitlements'},
  {id:'customer-import',label:'批量导入',icon:'plus'}
]
