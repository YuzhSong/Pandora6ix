import type { IconName } from '../components/Icon.tsx'

export const crmNavigation:{id:string;label:string;icon:IconName;section?:'timeline'|'followups'|'plans'|'orders'}[]=[
  {id:'crm-customers',label:'客户',icon:'people'},
  {id:'crm-timeline',label:'客户时间轴',icon:'chart',section:'timeline'},
  {id:'crm-plans',label:'线下联系',icon:'tasks',section:'plans'},
  {id:'crm-orders',label:'订单消费',icon:'layers',section:'orders'},
  {id:'crm-followups',label:'跟进记录',icon:'journal',section:'followups'},
  {id:'crm-activities',label:'内部活动',icon:'tasks'},
  {id:'crm-entitlements',label:'赠礼与中奖',icon:'tags'},
  {id:'customer-import',label:'批量导入',icon:'plus'}
]
