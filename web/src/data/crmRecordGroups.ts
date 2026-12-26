export function groupCustomerRecords<T extends {customerId:string;customerName:string}>(rows:T[]) {
  const groups=new Map<string,{id:string;name:string;items:T[]}>()
  for(const row of rows){let group=groups.get(row.customerId);if(!group){group={id:row.customerId,name:row.customerName,items:[]};groups.set(row.customerId,group)}group.items.push(row)}
  return [...groups.values()]
}

export function activityDateKey(value?:string) {
  if(!value)return ''
  const date=new Date(value)
  return Number.isNaN(date.getTime())?'':new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'}).format(date)
}

export function groupActivityRecords<T extends {occurredAt?:string}>(rows:T[]) {
  const groups=new Map<string,T[]>()
  for(const row of rows){const key=activityDateKey(row.occurredAt);const items=groups.get(key)??[];items.push(row);groups.set(key,items)}
  return [...groups].map(([date,items])=>({date,items}))
}

export function groupContactPlans<T extends {status?:string;occurredAt?:string}>(rows:T[],now:number){
 const groups=[{id:'overdue',title:'已逾期',items:[] as T[]},{id:'pending',title:'待联系',items:[] as T[]},{id:'closed',title:'已结束',items:[] as T[]}]
 for(const row of rows){const index=row.status==='PENDING'?(row.occurredAt&&Date.parse(row.occurredAt)<now?0:1):2;groups[index].items.push(row)}
 return groups
}
