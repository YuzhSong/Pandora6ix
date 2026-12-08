import { useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { notifyServiceAccessDenied, servicePath } from '../api/customerService.ts'
import type { ServiceProfile } from '../api/customerService.ts'
import type { CustomerImportRecord } from '../data/customerImport.ts'
import { appendMallOrders, readMallCsv, readMallWorkbook } from '../data/mallCustomerImport.ts'
import { Select } from './Select.tsx'

export function CustomerOrderImport({profile,onSaved,onPending,onDirty}:{profile:ServiceProfile;onSaved:()=>void;onPending:(value:boolean)=>void;onDirty:()=>void}){
  const input=useRef<HTMLInputElement>(null),pending=useRef(false)
  const [groups,setGroups]=useState<CustomerImportRecord[]>([]),[selected,setSelected]=useState(''),[confirmed,setConfirmed]=useState(false),[busy,setBusy]=useState(false),[error,setError]=useState(''),[blocked,setBlocked]=useState(false)
  const group=groups[Number(selected)]
  let preview:ReturnType<typeof appendMallOrders>|undefined,previewError=''
  if(group){try{preview=appendMallOrders((profile.details.mallRecords as Record<string,string>[]|undefined)??[],group.mallRecords??[])}catch(reason){previewError=errorMessage(reason)}}
  async function read(event:ChangeEvent<HTMLInputElement>){
    const file=event.currentTarget.files?.[0];event.currentTarget.value='';if(!file||pending.current)return
    setGroups([]);setSelected('');setConfirmed(false);setError('')
    if(!/\.(csv|xlsx)$/i.test(file.name)||file.size>1_000_000){setError('请选择 1 MB 以内的商城 CSV 或 XLSX 文件。');return}
    setBusy(true)
    try{const bytes=await file.arrayBuffer();const values=/\.xlsx$/i.test(file.name)?await readMallWorkbook(bytes):await readMallCsv(new TextDecoder('utf-8',{fatal:true}).decode(bytes));setGroups(values);setSelected('0');onDirty()}catch(reason){setError(errorMessage(reason))}finally{setBusy(false)}
  }
  async function save(){
    if(pending.current||!confirmed||!preview?.added||blocked)return
    pending.current=true;setBusy(true);onPending(true);setError('')
    const details=Object.fromEntries(['contactName','phone','email','membershipNumber','membershipTier','membershipStatus','membershipExpiresOn'].map(key=>[key,profile.details[key]??null]))
    try{await apiClient.request(servicePath(profile.id),{method:'PATCH',body:{expectedVersion:profile.version,name:profile.name,customerType:profile.customerType,details:{...details,mallRecords:preview.records}}});setGroups([]);setConfirmed(false);onSaved()}catch(reason){setError(`${errorMessage(reason)} 请重新加载客户，核对订单后再导入。`);setBlocked(true);notifyServiceAccessDenied(servicePath(profile.id),reason)}finally{pending.current=false;setBusy(false);onPending(false)}
  }
  return <section className="service-record-card"><div className="service-section-heading"><h4>追加商城购买记录</h4><button className="button secondary" disabled={busy||blocked} onClick={()=>input.current?.click()}>{busy?'正在处理…':'选择商城 CSV / Excel'}</button><input ref={input} hidden type="file" accept=".csv,.xlsx" onChange={event=>void read(event)}/></div><p>导入目标：{profile.name}。请确认商城分组属于该客户，收货人和收货电话可能与客户本人不同。</p>
    {groups.length>0&&<><Select label="选择商城会员分组" value={selected} disabled={busy||blocked} options={groups.map((g,index)=>({value:String(index),label:`${g.cells[0]} · 收货电话 ${g.cells[5]||'未填写'} · ${g.mallRecords?.length??0} 条记录`}))} onChange={value=>{setSelected(value);setConfirmed(false);onDirty()}}/>
      {preview&&<p>新增 {preview.added} 条，相同订单跳过 {preview.skipped} 条。其他分组不会导入。</p>}
      {group&&<div className="table-wrap"><table><thead><tr><th>订单编号</th><th>商品信息</th><th>下单时间</th></tr></thead><tbody>{group.mallRecords?.map((r,i)=><tr key={i}><td>{r['订单编号']||'缺少编号'}</td><td>{r['商品信息']||'—'}</td><td>{r['下单时间']||'—'}</td></tr>)}</tbody></table></div>}
      <label><input type="checkbox" checked={confirmed} disabled={busy||blocked} onChange={event=>setConfirmed(event.target.checked)}/>我已核对以上记录属于客户“{profile.name}”</label><button className="button primary" disabled={!confirmed||!preview?.added||busy||blocked} onClick={()=>void save()}>确认追加到此客户</button></>}
    {(error||previewError)&&<p role="alert" className="error-message">{error||previewError}</p>}
  </section>
}
