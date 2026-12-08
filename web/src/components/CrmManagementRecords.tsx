import { useEmployeeLabel } from './CrmPeopleContext.ts'
import { useEffect, useRef, useState } from 'react'
import { useServiceQuery, servicePath, serviceTime, recordTypes, serviceMethods } from '../api/customerService.ts'
import type { ServicePage, ServiceRecord } from '../api/customerService.ts'
import type { Person } from '../data/types.ts'
import { CrmRecordDrawer } from './CrmRecordDrawer.tsx'
import { CrmRecordCollection } from './CrmRecordCollection.tsx'
import type { ManagementRecord } from './CrmRecordCollection.tsx'
import { CustomerTimelineBoard } from './CustomerTimelineBoard.tsx'
import { ContactArrangementDialog } from './ContactArrangementDialog.tsx'
import { CustomerWorkspace } from './CustomerWorkspace.tsx'
import { DateField } from './DateTimeField.tsx'
import { Select } from './Select.tsx'

type Row=ManagementRecord
const kinds={...recordTypes,ENTITLEMENT:'权益配置',PLAN:'联系安排'}
const statuses:Record<string,string>={PENDING:'待处理',COMPLETED:'已完成',CANCELLED:'已取消',OVERDUE:'已逾期',ENABLED:'可使用',DISABLED:'已停用'}
export function CrmManagementRecords({section,title,revision,people,active=true}:{active?:boolean;section:'timeline'|'followups'|'activities'|'entitlements'|'plans'|'orders';title:string;revision:number;people:Person[]}){
 const [followupView,setFollowupView]=useState<'timeline'|'list'>('timeline')
 const [orderView,setOrderView]=useState<'timeline'|'list'>('timeline')
 const boardView=section==='timeline'||section==='orders'&&orderView==='timeline'||section==='followups'&&followupView==='timeline'
 const employeeLabel=useEmployeeLabel()
 const [localRevision,setLocalRevision]=useState(0),[arranging,setArranging]=useState(false)
 const [now,setNow]=useState(()=>Date.now())
 useEffect(()=>{if(!active||section!=='plans')return;const timer=window.setInterval(()=>setNow(Date.now()),60000);return()=>window.clearInterval(timer)},[active,section])
 const defaultType={timeline:'ALL',followups:'FOLLOWUP',activities:'ACTIVITY',entitlements:'ENTITLEMENT',plans:'PLAN',orders:'ORDER'}[section]
 const [type,setType]=useState(defaultType),[keyword,setKeyword]=useState(''),[draft,setDraft]=useState(''),[executor,setExecutor]=useState(''),[from,setFrom]=useState(''),[to,setTo]=useState(''),[status,setStatus]=useState(''),[cursor,setCursor]=useState<string|null>(null),[back,setBack]=useState<(string|null)[]>([]),[selected,setSelected]=useState<Row|null>(null),[opened,setOpened]=useState<Row|null>(null)
 const drawerSelected=!!selected&&['FOLLOWUP','ACTIVITY','ENTITLEMENT','ORDER','SERVICE'].includes(selected.type)
 const detailRef=useRef<HTMLElement>(null)
 useEffect(()=>{if(selected&&!drawerSelected){detailRef.current?.scrollIntoView({block:'start',behavior:'smooth'});detailRef.current?.focus({preventScroll:true})}},[selected,drawerSelected])
 function reset(){setCursor(null);setBack([]);setSelected(null)}
 const params=new URLSearchParams({limit:'20',type,keyword,executorUserId:executor,from,to,status});if(cursor)params.set('cursor',cursor)
 const records=useServiceQuery<ServicePage<Row>>(active&&!boardView?`/admin/crm/records?${params}`:null,`${revision}:${localRevision}`)
 const detail=useServiceQuery<ServiceRecord & {orderRecord?:Record<string,string>}>(active&&selected?servicePath(selected.customerId,`/service-records/${selected.type}/${selected.recordId}`):null,localRevision)
 return <section className="panel crm-record-desk"><header className="panel-heading"><h2>{title}</h2>{section==='followups'&&<button className="button secondary" onClick={()=>{setFollowupView(v=>v==='timeline'?'list':'timeline');setSelected(null)}}>{followupView==='timeline'?'切换跟进列表':'切换客户时间轴'}</button>}{section==='orders'&&<button className="button secondary" onClick={()=>{setOrderView(v=>v==='timeline'?'list':'timeline');setSelected(null)}}>{orderView==='timeline'?'切换订单列表':'切换客户时间轴'}</button>}{section==='plans'&&<button className="button primary" onClick={()=>setArranging(true)}>新增联系安排</button>}</header>

 <div className="crm-record-tools"><form onSubmit={event=>{event.preventDefault();setKeyword(draft.trim());reset()}}><input aria-label="搜索客户或记录" placeholder={boardView?'搜索客户名称':'搜索客户或记录'} value={draft} maxLength={128} onChange={event=>setDraft(event.target.value)}/><button className="button secondary">搜索</button></form>
 {section==='timeline'&&<Select label="记录类型" value={type} options={[{value:'ALL',label:'全部记录'},...Object.entries(recordTypes).map(([value,label])=>({value,label}))]} onChange={value=>{setType(value);reset()}}/>}
 {section!=='orders'&&section!=='entitlements'&&<Select fitOptions label="执行员工" value={executor} options={[{value:'',label:'全部执行员工'},...people.filter(p=>!p.roles.includes('ADMIN')&&!p.roles.includes('FOUNDER')).map(p=>({value:p.id,label:employeeLabel(p)}))]} onChange={value=>{setExecutor(value);reset()}}/>}
 {!boardView&&<> <label className="crm-record-date">开始日期<DateField label="开始日期" value={from} onChange={value=>{setFrom(value);reset()}}/></label><label className="crm-record-date">结束日期<DateField label="结束日期" value={to} onChange={value=>{setTo(value);reset()}}/></label></>}
 {['plans','entitlements'].includes(section)&&<Select label="状态" value={status} options={[{value:'',label:'全部状态'},...(section==='plans'?['PENDING','OVERDUE','COMPLETED','CANCELLED']:['ENABLED','DISABLED']).map(value=>({value,label:statuses[value]}))]} onChange={value=>{setStatus(value);reset()}}/>}
 </div>{selected&&!drawerSelected&&<section ref={detailRef} tabIndex={-1} className="service-record-detail crm-selected-record"><div className="service-section-heading"><h3>{kinds[selected.type as keyof typeof kinds]} · {selected.customerName}</h3><button className="text-button" onClick={()=>setSelected(null)}>收起详情</button></div>{!detail.data?<p role={detail.error?'alert':'status'}>{detail.error||'正在加载…'}</p>:<dl className="service-facts">{Object.entries(detail.data.orderRecord??detail.data).filter(([key,value])=>value!=null&&!(selected.type==='ENTITLEMENT'&&['status','completedAt'].includes(key))&&!['id','customerId','enterpriseId','executorUserId','recorderUserId','version','activityId','entitlementId','sourceFollowupId','completedFollowupId','updatedAt'].includes(key)).map(([key,value])=><div key={key}><dt>{({occurredAt:'发生时间',occurredOn:'发生日期',createdAt:'录入时间',executorName:'执行员工',recorderName:'录入人',method:'联系渠道',content:'跟进内容',feedback:'客户反馈',outcome:'处理结果',nextContactAt:'下次联系',activityType:'活动类型',title:'名称',note:'说明',result:'本次结果',dueAt:'联系时间',instruction:'联系内容',status:'状态',enabled:'权益可用状态',kind:'类别'} as Record<string,string>)[key]||key}</dt><dd>{key.endsWith('At')?serviceTime(String(value)):(selected.type==='PLAN'&&key==='status'&&value==='PENDING'&&detail.data?.dueAt&&Date.parse(detail.data.dueAt)<now?'已逾期':key==='enabled'?(value?'可使用':'已停用'):serviceMethods[String(value)]||statuses[String(value)]||({BENEFIT:'会员权益',SERVICE:'服务项目',VISIT:'参访',SALON:'沙龙',OTHER:'其他'} as Record<string,string>)[String(value)]||String(value))}</dd></div>)}</dl>}<button className="text-button" onClick={()=>setOpened(selected)}>查看客户完整资料</button>{detail.data?.completedFollowupId&&<button className="text-button" onClick={()=>setSelected({...selected,type:'FOLLOWUP',recordId:detail.data!.completedFollowupId!})}>查看完成跟进</button>}</section>}
 {boardView?<CustomerTimelineBoard orderOnly={section==='orders'} followupOnly={section==='followups'} key={`${type}:${keyword}:${executor}`} active={active} revision={`${revision}:${localRevision}`} type={type} keyword={keyword} executor={executor} onClearDetail={()=>setSelected(null)} onEvent={setSelected} onCustomer={customer=>setOpened({id:customer.id,recordId:customer.id,type:'PROFILE',customerId:customer.id,customerName:customer.name,title:customer.name,createdAt:''})}/>:<><CrmRecordCollection section={section} rows={records.data?.items} error={records.error} now={now} onCustomer={setOpened} onDetail={setSelected}/>
 <footer className="table-footer"><span>本页 {records.data?.items.length??0} 条</span><div className="crm-customer-pagination"><button className="button secondary" disabled={!back.length||!records.data} onClick={()=>{setCursor(back.at(-1)??null);setBack(v=>v.slice(0,-1));setSelected(null)}}>上一页</button><span>第 {back.length+1} 页</span><button className="button secondary" disabled={!records.data?.nextCursor} onClick={()=>{setBack(v=>[...v,cursor]);setCursor(records.data!.nextCursor);setSelected(null)}}>下一页</button></div></footer>
</>}
 {active&&selected&&drawerSelected&&<CrmRecordDrawer key={`${selected.type}:${selected.recordId}`} record={selected} detail={detail.data} error={detail.error} revision={localRevision} onClose={()=>setSelected(null)} onRetry={()=>setLocalRevision(v=>v+1)} onCustomer={()=>{setOpened(selected);setSelected(null)}}/>}
 {active&&arranging&&<ContactArrangementDialog customer={null} onClose={()=>setArranging(false)} onSaved={()=>{setArranging(false);setLocalRevision(v=>v+1)}}/>}
 {active&&opened&&<CustomerWorkspace key={opened.customerId} id={opened.customerId} name={opened.customerName} initialSection={opened.type==='PLAN'?'followups':opened.type==='ENTITLEMENT'||opened.type==='SERVICE'?'entitlements':opened.type==='ACTIVITY'?'activities':opened.type==='ORDER'?'orders':opened.type==='PROFILE'?'profile':'followups'} onClose={()=>setOpened(null)} onChanged={()=>{setLocalRevision(value=>value+1);setSelected(null)}}/>}
 </section>
}
