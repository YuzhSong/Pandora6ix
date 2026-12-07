import './crmUi.css'
import { CustomerOrderImport } from './CustomerOrderImport.tsx'
import { CrmCustomerDialog } from './CrmCustomerDialog.tsx'
import { ContactArrangementDialog } from './ContactArrangementDialog.tsx'
import { CustomerContactPlans } from './CustomerContactPlans.tsx'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { apiClient } from '../api/config.ts'
import { readCrmDetails } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import { notifyServiceAccessDenied, recordTypes, serviceMethods, servicePath, serviceTime, useServiceQuery } from '../api/customerService.ts'
import type { ServiceContext, ServicePage, ServiceProfile, ServiceRecord, TimelineRecord } from '../api/customerService.ts'
import { customerSources, customerTypes, membershipStatuses } from '../data/customerImport.ts'
import { mallHeaders } from '../data/mallCustomerImport.ts'
import { CustomerAllocationDialog } from './CustomerAllocationDialog.tsx'
import { Icon } from './Icon.tsx'
import type { IconName } from './Icon.tsx'
import { Select } from './Select.tsx'
import './customerWorkspace.css'
const sections={profile:'客户资料',timeline:'时间轴',orders:'订单消费',followups:'客户跟进',activities:'活动记录',entitlements:'会员权益'}
type Section=keyof typeof sections
type Editor={kind:'entitlement'}
const detailLabels:Record<string,string>={occurredAt:'发生时间',occurredOn:'发生日期',createdAt:'录入时间',executorName:'执行人员',recorderName:'录入人员',method:'跟进方式',content:'跟进内容',feedback:'客户反馈',outcome:'处理结果',nextContactAt:'下次联系',activityType:'活动类型',title:'名称',note:'记录说明',kind:'类别',status:'状态',result:'服务结果'}
const activityTypes:Record<string,string>={VISIT:'参访',SALON:'沙龙',SERVICE:'客户服务',OTHER:'其他'}
const statusLabels:Record<string,string>={PENDING:'待完成',COMPLETED:'已完成',CANCELLED:'未执行 / 已取消',BENEFIT:'会员权益',SERVICE:'服务项目'}
function State({error,children}:{error?:string;children?:ReactNode}){return <div className="service-state" role={error?'alert':'status'}>{error||children||'正在加载…'}</div>}
function RecordDetail({record}:{record:ServiceRecord}){return <dl className="service-facts">{Object.entries(detailLabels).filter(([key])=>record[key as keyof ServiceRecord]!=null).map(([key,label])=>{const value=String(record[key as keyof ServiceRecord]);return <div key={key}><dt>{label}</dt><dd>{key.endsWith('At')?serviceTime(value):key==='method'?serviceMethods[value]||value:key==='activityType'?activityTypes[value]||value:statusLabels[value]||value}</dd></div>})}</dl>}
export function CustomerWorkspace({id,name,onClose,onChanged,embedded=false,openCustomers=[],onSelect,initialSection='profile',focused=false,onDirtyChange,onPendingChange,onViewed}:{id:string;name:string;onClose:()=>void;onChanged?:()=>void;embedded?:boolean;initialSection?:Section;focused?:boolean;onDirtyChange?:(value:boolean)=>void;onPendingChange?:(value:boolean)=>void;openCustomers?:{id:string;name:string}[];onSelect?:(id:string)=>void;onViewed?:(customer:{id:string;name:string})=>void}){
 const dialog=useRef<HTMLDialogElement>(null)
 const [section,setSection]=useState<Section>(initialSection),[revision,setRevision]=useState(0),[editor,setEditor]=useState<Editor|null>(null),[editingProfile,setEditingProfile]=useState(false),[arranging,setArranging]=useState(false),[allocation,setAllocation]=useState<Awaited<ReturnType<typeof readCrmDetails>>|null>(null),[notice,setNotice]=useState(''),[allocationBusy,setAllocationBusy]=useState(false),[accessDenied,setAccessDenied]=useState(false)
 const dirty=useRef(false),pending=useRef(false)
 const context=useServiceQuery<ServiceContext>(servicePath(id,'/service-context'),revision),profile=useServiceQuery<ServiceProfile>(servicePath(id),revision)
 const current=profile.data,grants=context.data,currentName=profile.data?.name
 useEffect(()=>{const element=dialog.current;if(!embedded)element?.showModal();return()=>element?.close()},[embedded])
 useEffect(()=>{if(currentName)onViewed?.({id,name:currentName})},[id,currentName,onViewed])
 useEffect(()=>{const denied=(event:Event)=>{if((event as CustomEvent<string>).detail===id){setAccessDenied(true);dirty.current=false}};window.addEventListener('customer-service-access-denied',denied);return()=>window.removeEventListener('customer-service-access-denied',denied)},[id])
 function discard(){const allowed=!pending.current&&(!dirty.current||window.confirm('有未保存的记录，确定放弃吗？'));if(allowed)onDirtyChange?.(false);return allowed}
 function markDirty(){dirty.current=true;onDirtyChange?.(true)}
 function markPending(value:boolean){pending.current=value;onPendingChange?.(value)}
 function close(){if(discard())onClose()}
 function navigate(next:Section){if(!discard())return;setEditor(null);dirty.current=false;setSection(next)}
 function saved(){setEditor(null);dirty.current=false;onDirtyChange?.(false);setRevision(v=>v+1);setNotice('客户信息已更新。');onChanged?.()}
 async function allocate(){setAllocationBusy(true);setNotice('');try{setAllocation(await readCrmDetails(apiClient,id,new AbortController().signal))}catch(error){setNotice(errorMessage(error))}finally{setAllocationBusy(false)}}
 const body=<><header className="service-workspace-head"><div><span className="service-eyebrow">客户详情</span><h2 id={`customer-workspace-${id}`}>{current?.name||name}</h2>{current&&<div className="service-identity-facts"><span>{customerTypes[current.customerType as keyof typeof customerTypes]||current.customerType}</span>{current.details.membershipTier&&<span>{String(current.details.membershipTier)}</span>}{current.details.phone&&<span>{String(current.details.phone)}</span>}</div>}</div><button className="button secondary" disabled={allocationBusy} onClick={close}>返回客户列表<Icon name="close" size={16}/></button></header>
 {openCustomers.length>1&&<nav className="service-customer-tabs" aria-label="已打开客户">{openCustomers.map(customer=><button key={customer.id} aria-current={customer.id===id?'page':undefined} onClick={()=>{if(customer.id!==id&&discard())onSelect?.(customer.id)}}>{customer.name}</button>)}</nav>}
 {accessDenied||context.error||profile.error?<><State error={accessDenied?'记录暂不可访问，分配或授权可能已调整，请重新加载客户。':context.error||profile.error}/><button className="button secondary" onClick={()=>{setAccessDenied(false);setEditor(null);setRevision(v=>v+1)}}>重新加载</button></>:!current||!grants?<State/>:<><div className="service-workspace-summary"><div className="service-summary-copy"><span>服务说明</span><p>{current.serviceInstruction||(current.ownerUserId?'暂未填写本次服务说明':'尚未分配服务员工，可先完善客户资料')}</p></div><div className="service-next-contact"><span>下次联系</span><p>{grants.nextContactAt?serviceTime(grants.nextContactAt):'暂无安排'}</p></div><div className="service-quick-actions"><button className="button primary" onClick={()=>setArranging(true)}>安排联系</button><button className="button secondary" onClick={()=>setEditingProfile(true)}>编辑资料</button><button className="button secondary" disabled={allocationBusy} onClick={()=>void allocate()}>{current.ownerUserId?'调整分配与授权':'分配与授权'}</button></div></div>
 <div className={`service-workspace-main${focused?' service-workspace-focused':''}`}>{!focused&&<ServiceNavigation section={section} onSelect={navigate}/>}<div className="service-workspace-body">{notice&&<p role="status" className="service-notice">{notice}</p>}
 {editor?<ServiceEditor id={id} onSaved={saved} onDirty={markDirty} onPending={markPending} onCancel={()=>{if(discard()){setEditor(null);dirty.current=false}}}/>:section==='profile'?<ProfileSection profile={current}/>:section==='orders'?<><CustomerOrderImport key={revision} profile={current} onSaved={saved} onPending={markPending} onDirty={markDirty}/><OrdersSection profile={current}/></>:section==='timeline'?<TimelineSection id={id} revision={revision}/>:<>{section==='followups'&&<CustomerContactPlans id={id} context={grants} revision={revision} authorized={!!current.visibleFields?.includes('records:followups')} onChanged={saved} onDirty={markDirty} onPending={markPending} onDiscard={()=>{dirty.current=false;onDirtyChange?.(false)}}/>}<RecordSection key={section} id={id} section={section} revision={revision} onEdit={setEditor} onChanged={saved}/></>}</div></div>
 {arranging&&<ContactArrangementDialog customer={{id,name:current.name}} onClose={()=>setArranging(false)} onSaved={()=>{setArranging(false);saved()}}/>}{editingProfile&&<CrmCustomerDialog profile={current} onClose={()=>setEditingProfile(false)} onCreated={()=>{setEditingProfile(false);saved()}}/>}{allocation&&<CustomerAllocationDialog id={id} name={current.name} people={grants.people} profile={allocation} onContinue={()=>setArranging(true)} onClose={()=>setAllocation(null)} onSaved={message=>{setAllocation(null);setRevision(v=>v+1);setNotice(message);onChanged?.()}}/>}</>}</>
 return embedded?<section className="service-workspace">{body}</section>:<dialog ref={dialog} className="service-workspace service-workspace-dialog" aria-labelledby={`customer-workspace-${id}`} onCancel={event=>{event.preventDefault();close()}}>{body}</dialog>
}
function ServiceNavigation({section,onSelect}:{section:Section;onSelect:(section:Section)=>void}){
 const groups:{title:string;items:{key:Section;icon:IconName;description:string}[]}[]=[{title:'客户档案',items:[{key:'profile',icon:'people',description:'基本信息与会员资格'},{key:'orders',icon:'layers',description:'商城订单与购买明细'}]},{title:'服务过程',items:[{key:'followups',icon:'journal',description:'联系内容、反馈与下次安排'},{key:'activities',icon:'tasks',description:'活动参与及服务结果'},{key:'entitlements',icon:'tags',description:'权益内容及逐次使用'}]},{title:'历史回看',items:[{key:'timeline',icon:'chart',description:'按发生时间查看全部业务'}]}]
 return <><aside className="service-sidebar"><nav aria-label="客户工作台导航">{groups.map(group=><div className="service-nav-group" key={group.title}><h3>{group.title}</h3>{group.items.map(item=><button key={item.key} aria-current={section===item.key?'page':undefined} onClick={()=>onSelect(item.key)}><Icon name={item.icon} size={18}/><span>{sections[item.key]}<small>{item.description}</small></span></button>)}</div>)}</nav></aside><div className="service-mobile-navigation"><Select label="客户工作台内容" value={section} options={Object.entries(sections).map(([value,label])=>({value,label}))} onChange={value=>onSelect(value as Section)}/></div></>
}
function ProfileSection({profile}:{profile:ServiceProfile}) {
  const basic:[string,string][]=[['客户名称',profile.name]]
  const customerType=profile.customerType || (typeof profile.details.customerType==='string'?profile.details.customerType:undefined)
  const source=profile.source || (typeof profile.details.source==='string'?profile.details.source:undefined)
  if(customerType)basic.push(['客户类型',customerTypes[customerType as keyof typeof customerTypes]||customerType])
  if(source)basic.push(['来源',customerSources[source as keyof typeof customerSources]||source])
  if(profile.sourceCustomerId)basic.push(['来源客户编号',profile.sourceCustomerId])
  for(const [key,label]of Object.entries({contactName:'联系人',phone:'联系电话',email:'电子邮箱'}))if(Object.hasOwn(profile.details,key))basic.push([label,String(profile.details[key]||'—')])
  const member:[string,string][]=[]
  for(const [key,label]of Object.entries({membershipNumber:'会员编号',membershipTier:'会员等级',membershipStatus:'会员状态',membershipExpiresOn:'会员到期日'}))if(Object.hasOwn(profile.details,key))member.push([label,key==='membershipStatus'?membershipStatuses[profile.details[key] as keyof typeof membershipStatuses]||String(profile.details[key]||'—'):String(profile.details[key]||'—')])
  const legacy=(profile.details.mallRecords as Record<string,string>[]|undefined)?.[0]
  const summary:[string,string][]=[]
  for(const key of ['会员备注','会员权益已省金额','活动参与次数','未中奖次数'])if(legacy?.[key])summary.push([key,legacy[key]])
  function card(title:string,rows:[string,string][],note?:string){return <section className="service-profile-card"><h3>{title}</h3>{note&&<p className="service-card-description">{note}</p>}{rows.length?<dl className="service-facts">{rows.map(([label,value])=><div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>:<p className="service-card-description">暂未填写资料。</p>}</section>}
  return <div className="service-profile-cards">{card('基本信息',basic)}{card('会员资格',member)}{summary.length>0&&card('商城资料摘要',summary)}</div>
}

function OrdersSection({profile}:{profile:ServiceProfile}){
 const orders=(profile.details.mallRecords as Record<string,string>[]|undefined)??[]
 return <><h3>商城订单 <span className="service-count">{orders.length} 条资料</span></h3>{orders.length?orders.map((record,index)=><details key={index} className="service-record-card"><summary>{record['订单编号']||`订单资料 ${index+1}`}<span>{record['商品信息']||'查看已授权内容'}</span><span>{record['下单时间']||'下单时间未记录'}</span></summary><dl className="service-facts">{mallHeaders.filter(key=>!['用户名称','会员到期日','会员备注','会员权益已省金额','活动参与次数','未中奖次数'].includes(key)&&Object.hasOwn(record,key)).map(key=><div key={key}><dt>{key}</dt><dd>{record[key]||'—'}</dd></div>)}</dl></details>):<State>暂无订单记录。</State>}</>
}
function TimelineDetail({id,event,onClose}:{id:string;event:TimelineRecord;onClose:()=>void}){
 const detail=useServiceQuery<ServiceRecord & {orderRecord?:Record<string,string>}>(servicePath(id,`/service-records/${event.type}/${encodeURIComponent(event.recordId)}`))
 return <section className="service-record-detail"><div className="service-section-heading"><h3>记录详情</h3><button className="text-button" onClick={onClose}>收起详情</button></div>{!detail.data?<State error={detail.error}/>:event.type==='ORDER'?<dl className="service-facts">{Object.entries(detail.data.orderRecord??{}).map(([key,value])=><div key={key}><dt>{key}</dt><dd>{value||'—'}</dd></div>)}</dl>:<RecordDetail record={detail.data}/>}</section>
}
function TimelineSection({id,revision}:{id:string;revision:number}){
 const [type,setType]=useState(''),[cursor,setCursor]=useState<string|null>(null),[back,setBack]=useState<(string|null)[]>([]),[selected,setSelected]=useState<TimelineRecord|null>(null)
 const query=new URLSearchParams({limit:'20',type});if(cursor)query.set('cursor',cursor)
 const result=useServiceQuery<ServicePage<TimelineRecord>>(servicePath(id,`/timeline?${query}`),revision)
 return <><div className="service-section-heading"><h3>客户业务时间轴</h3><Select label="时间轴类型" value={type} options={[{value:'',label:'全部记录'},...Object.entries(recordTypes).map(([value,label])=>({value,label}))]} onChange={value=>{setType(value);setCursor(null);setBack([]);setSelected(null)}}/></div>{selected&&<TimelineDetail key={selected.id} id={id} event={selected} onClose={()=>setSelected(null)}/>}
 {!result.data?<State error={result.error}/>:!result.data.items.length?<State>暂无业务历史。</State>:<ol className="service-timeline">{result.data.items.map(item=><li key={item.id}><span className={`badge customer-tag customer-tag-${item.type==='FOLLOWUP'?'blue':item.type==='ORDER'?'amber':'teal'}`}>{recordTypes[item.type]}</span><time>{item.type==='ACTIVITY'?new Intl.DateTimeFormat('zh-CN',{timeZone:'Asia/Shanghai',dateStyle:'medium'}).format(new Date(item.occurredAt)):serviceTime(item.occurredAt)}</time><h4><button className="text-button" onClick={()=>setSelected(item)}>{item.title}</button></h4>{item.note&&<p>{item.note}</p>}<small>{item.executorName?`执行：${item.executorName} · `:''}录入：{serviceTime(item.createdAt)}</small></li>)}</ol>}
 <div className="service-pagination"><button className="button secondary" disabled={!back.length||!result.data} onClick={()=>{setCursor(back.at(-1)??null);setBack(v=>v.slice(0,-1));setSelected(null)}}>上一页</button><span>第 {back.length+1} 页</span><button className="button secondary" disabled={!result.data?.nextCursor} onClick={()=>{setBack(v=>[...v,cursor]);setCursor(result.data!.nextCursor);setSelected(null)}}>下一页</button></div></>
}
function RecordSection({id,section,revision,onEdit,onChanged}:{id:string;section:'followups'|'activities'|'entitlements';revision:number;onEdit:(editor:Editor)=>void;onChanged:()=>void}){
 const [cursor,setCursor]=useState<string|null>(null),[back,setBack]=useState<(string|null)[]>([]),[uses,setUses]=useState<string|null>(null)
 const result=useServiceQuery<ServicePage<ServiceRecord>>(servicePath(id,`/${section}?limit=20${cursor?'&cursor='+encodeURIComponent(cursor):''}`),revision)
 return <><div className="service-section-heading"><h3>{sections[section]}</h3>{section==='entitlements'&&<button className="button primary" onClick={()=>onEdit({kind:'entitlement'})}>配置权益 / 服务</button>}</div>{!result.data?<State error={result.error}/>:!result.data.items.length?<State>{section==='entitlements'?'尚未配置具体权益；会员等级不会自动生成权益。':`暂无${sections[section]}。`}</State>:result.data.items.map(record=><article className="service-record-card" key={record.id}><div className="service-section-heading"><h4>{record.title||record.content}</h4>{section==='entitlements'&&<div className="service-inline-actions"><button className="button secondary" onClick={()=>setUses(uses===record.id?null:record.id)}>使用记录</button><EntitlementStatus id={id} record={record} onChanged={onChanged}/></div>}</div><RecordDetail record={section==='entitlements'?{...record,status:undefined}:record}/>{section==='entitlements'&&<span className={`badge customer-tag customer-tag-${record.enabled===false?'neutral':'green'}`}>{record.enabled===false?'已停用':'可使用'}</span>}{uses===record.id&&<UsesSection id={id} entitlementId={record.id} revision={revision}/>}</article>)}
 <div className="service-pagination"><button className="button secondary" disabled={!back.length||!result.data} onClick={()=>{setCursor(back.at(-1)??null);setBack(v=>v.slice(0,-1))}}>上一页</button><span>第 {back.length+1} 页</span><button className="button secondary" disabled={!result.data?.nextCursor} onClick={()=>{setBack(v=>[...v,cursor]);setCursor(result.data!.nextCursor)}}>下一页</button></div></>
}
function EntitlementStatus({id,record,onChanged}:{id:string;record:ServiceRecord;onChanged:()=>void}){
 const [busy,setBusy]=useState(false),[error,setError]=useState('')
 async function save(){if(busy)return;setBusy(true);setError('');try{await apiClient.request(servicePath(id,`/entitlements/${record.id}/enabled`),{method:'PATCH',body:{expectedVersion:record.version,enabled:record.enabled===false}});onChanged()}catch(reason){setError(errorMessage(reason));notifyServiceAccessDenied(servicePath(id),reason)}finally{setBusy(false)}}
 return <><button className="button secondary" disabled={busy} onClick={()=>void save()}>{busy?'保存中…':record.enabled===false?'启用权益':'停用权益'}</button>{error&&<span role="alert">{error}</span>}</>
}
export function UsesSection({id,entitlementId,revision}:{id:string;entitlementId:string;revision:number}){
 const [cursor,setCursor]=useState<string|null>(null)
 const result=useServiceQuery<ServicePage<ServiceRecord>>(servicePath(id,`/entitlements/${entitlementId}/uses?limit=20${cursor?'&cursor='+encodeURIComponent(cursor):''}`),revision)
 return <section><h4>逐次服务事实</h4>{!result.data?<State error={result.error}/>:result.data.items.length?result.data.items.map(record=><RecordDetail key={record.id} record={record}/>):<p>尚未登记服务。</p>}<div className="service-inline-actions">{cursor&&<button className="text-button" onClick={()=>setCursor(null)}>返回最新记录</button>}{result.data?.nextCursor&&<button className="text-button" onClick={()=>setCursor(result.data!.nextCursor)}>下一页服务记录</button>}</div></section>
}
function ServiceEditor({id,onSaved,onCancel,onDirty,onPending}:{id:string;onSaved:()=>void;onCancel:()=>void;onDirty:()=>void;onPending:(value:boolean)=>void}){
 const [kind,setKind]=useState('BENEFIT'),[busy,setBusy]=useState(false),[error,setError]=useState('')
 const pending=useRef(false)
 async function submit(event:FormEvent<HTMLFormElement>){event.preventDefault();if(pending.current)return;const form=new FormData(event.currentTarget);pending.current=true;setBusy(true);onPending(true);setError('');try{await apiClient.request(servicePath(id,'/entitlements'),{method:'POST',body:{kind,title:String(form.get('title')||'').trim(),note:String(form.get('note')||'').trim()}});onSaved()}catch(reason){setError(errorMessage(reason))}finally{pending.current=false;setBusy(false);onPending(false)}}
 return <form className="service-editor" onSubmit={event=>void submit(event)} onChange={onDirty}><h3>配置权益 / 服务</h3><fieldset disabled={busy}><div className="service-form-grid"><label>项目类别<Select label="项目类别" value={kind} options={[{value:'BENEFIT',label:'会员权益'},{value:'SERVICE',label:'服务项目'}]} onChange={value=>{onDirty();setKind(value)}}/></label><label>名称<input name="title" required maxLength={128}/></label><label className="service-field-wide">权益内容<textarea name="note" maxLength={2000}/></label></div></fieldset>{error&&<p role="alert">{error}</p>}<footer className="service-editor-footer"><button className="button secondary" type="button" disabled={busy} onClick={onCancel}>取消</button><button className="button primary" disabled={busy}>{busy?'保存中…':'保存配置'}</button></footer></form>
}
