import { CrmSearchField } from './CrmSearchField.tsx'
import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/config.ts'
import { readCrmDetails } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import { useServiceQuery, servicePath } from '../api/customerService.ts'
import type { ServiceContext, ServicePage, ServiceProfile } from '../api/customerService.ts'
import { CustomerContactPlans } from './CustomerContactPlans.tsx'
import { CustomerAllocationDialog } from './CustomerAllocationDialog.tsx'
import { Select } from './Select.tsx'
import { Icon } from './Icon.tsx'
import './contactArrangementDialog.css'

export function ContactArrangementDialog({customer,onClose,onSaved}:{customer:{id:string;name:string}|null;onClose:()=>void;onSaved:()=>void}){
 const dialog=useRef<HTMLDialogElement>(null),dirty=useRef(false),pending=useRef(false)
 const [chosen,setChosen]=useState(customer),[draft,setDraft]=useState(''),[keyword,setKeyword]=useState(''),[cursor,setCursor]=useState<string|null>(null),[revision,setRevision]=useState(0),[allocation,setAllocation]=useState<Awaited<ReturnType<typeof readCrmDetails>>|null>(null),[loading,setLoading]=useState(false),[error,setError]=useState('')
 const customers=useServiceQuery<ServicePage<{id:string;name:string}>>(!chosen?`/crm/customers?limit=20&keyword=${encodeURIComponent(keyword)}${cursor?'&cursor='+encodeURIComponent(cursor):''}`:null)
 const profile=useServiceQuery<ServiceProfile>(chosen?servicePath(chosen.id):null,revision),context=useServiceQuery<ServiceContext>(chosen?servicePath(chosen.id,'/service-context'):null,revision)
 const authorized=!!profile.data?.ownerUserId&&!!profile.data.visibleFields?.includes('records:followups')&&!!context.data?.people.some(p=>p.id===profile.data?.ownerUserId)
 useEffect(()=>{const element=dialog.current;element?.showModal();return()=>element?.close()},[])
 async function allocate(){if(!chosen||loading)return;setLoading(true);setError('');try{setAllocation(await readCrmDetails(apiClient,chosen.id,new AbortController().signal))}catch(reason){setError(errorMessage(reason))}finally{setLoading(false)}}
 function close(){if(!pending.current&&(!dirty.current||window.confirm('有未保存的联系安排，确定放弃吗？')))onClose()}
 return <dialog ref={dialog} className="editor-dialog service-workspace contact-arrangement-dialog" aria-label="新增联系安排" onCancel={event=>{event.preventDefault();close()}}><header className="dialog-head"><h2>新增联系安排{chosen?` · ${chosen.name}`:''}</h2><button className="icon-button" aria-label="关闭联系安排" onClick={close}><Icon name="close"/></button></header><div className="dialog-body">
 {!chosen?<div className="contact-customer-picker"><CrmSearchField value={draft} query={keyword} onChange={setDraft} onSearch={value=>{setKeyword(value);setCursor(null)}} label="搜索安排对象" placeholder="搜索客户名称"/>{customers.data?<><div className="contact-customer-select"><span>选择客户</span><Select label="选择安排对象" value="" options={[{value:'',label:'请选择客户'},...customers.data.items.map(c=>({value:c.id,label:c.name}))]} onChange={value=>{const selected=customers.data?.items.find(c=>c.id===value);if(selected)setChosen(selected)}}/></div><div className="contact-customer-pagination"><button className="button secondary" disabled={!cursor} onClick={()=>setCursor(null)}>返回第一页</button><button className="button secondary" disabled={!customers.data.nextCursor} onClick={()=>setCursor(customers.data!.nextCursor)}>下一组客户</button></div>{!customers.data.items.length&&<p role="status">没有匹配的客户</p>}</>:<p role={customers.error?'alert':'status'}>{customers.error||'正在加载客户…'}</p>}</div>:profile.error||context.error?<p role="alert">{profile.error||context.error}</p>:!profile.data||!context.data?<p>正在加载授权…</p>:<>{!authorized?<div className="service-state"><p>此客户尚未具备联系安排所需的员工与跟进授权。</p>{context.data.canAssignCustomer&&<button className="button primary" disabled={loading} onClick={()=>void allocate()}>分配与授权</button>}</div>:<CustomerContactPlans key={`${chosen.id}:${revision}`} id={chosen.id} context={context.data} revision={revision} startNew authorized createOnly onChanged={onSaved} onDirty={()=>{dirty.current=true}} onPending={value=>{pending.current=value}} onDiscard={()=>{dirty.current=false;onClose()}}/>}
 {allocation&&<CustomerAllocationDialog id={chosen.id} name={chosen.name} people={context.data.people} profile={allocation} onClose={()=>setAllocation(null)} onSaved={()=>{setAllocation(null);setRevision(v=>v+1)}}/>}</>}
 {error&&<p role="alert">{error}</p>}</div></dialog>
}
