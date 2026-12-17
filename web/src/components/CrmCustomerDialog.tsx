import './crmUi.css'
import { useEmployeeLabel } from './CrmPeopleContext.ts'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { apiClient } from '../api/config.ts'
import { confirmCustomerDuplicates } from '../api/customerImport.ts'
import type { ServiceProfile } from '../api/customerService.ts'
import { createCrmCustomer } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportDraftRow, customerImportHeaders, customerSources, customerTypes, membershipStatuses, validateCustomerImportRows } from '../data/customerImport.ts'
import type { ServicePerson } from '../api/customerService.ts'
import { DateField } from './DateTimeField.tsx'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'

export function CrmOwnerSelect({ people, value, onChange, disabled, current, label = '服务员工' }: {
  people: ServicePerson[]; value: string; onChange: (value: string) => void; disabled?: boolean; current?: { id: string; name: string }; label?: string
}) {
  const employeeLabel=useEmployeeLabel()
  const options = people.filter(person => person.status !== 'DISABLED' && person.employmentStatus !== 'DEPARTED')
    .map(person => ({ value: person.id, label: employeeLabel(person) }))
  if (current && !options.some(option => option.value === current.id)) options.unshift({ value: current.id, label: employeeLabel({id:current.id,displayName:current.name}) })
  return <Select fitOptions label={label} value={value} onChange={onChange} disabled={disabled}
    options={[{ value: '', label: '未分配（撤销分配）' }, ...options]} />
}

export function CrmCustomerDialog({ onClose, onCreated, profile }: { onClose: () => void; onCreated: (id: string) => void; profile?:ServiceProfile }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [draft] = useState(()=>customerImportDraftRow(2))
  const [expiry, setExpiry] = useState(String(profile?.details.membershipExpiresOn??''))
  const [membershipNumber,setMembershipNumber]=useState(String(profile?.details.membershipNumber??''))
  const [isMember,setIsMember]=useState(profile?.details.isMember===true?'true':'false')
  const [blocked,setBlocked]=useState(false)
  const [type, setType] = useState(profile?.customerType??'PERSONAL')
  const [source, setSource] = useState(profile?.source??'MALL')
  useEffect(() => { const element = dialog.current; element?.showModal(); return () => element?.close() }, [])
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current || blocked) return
    const form = new FormData(event.currentTarget)
    pending.current = true; setBusy(true); setError('')
    try {
      const cells=customerImportHeaders.map((label,index)=>index===1?type:index===2?source:index===8?isMember:index===9?(isMember==='true'?expiry:''):String(form.get(label)??''))
      const [row] = validateCustomerImportRows([{...draft,cells}])
      if (!row.command || row.error) throw new Error(row.error ?? '请检查客户资料。')
      const {rowNumber: _rowNumber,...command} = row.command
      if(profile){await apiClient.request(`/crm/customers/${encodeURIComponent(profile.id)}`,{method:'PATCH',body:{expectedVersion:profile.version,name:command.name,customerType:command.customerType,details:command.details}});onCreated(profile.id)}
      else if(await confirmCustomerDuplicates([row.command]))onCreated(await createCrmCustomer(apiClient,command))
    } catch (cause) {
      if(cause instanceof ApiError && (cause.status===0 || cause.status>=500 || cause.code==='INVALID_RESPONSE'))setBlocked(true)
      setError(cause instanceof ApiError && (cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')
        ? '无法确认保存结果，请先在客户档案中核对。' : errorMessage(cause))
    } finally { pending.current = false; setBusy(false) }
  }
  return <dialog ref={dialog} className="editor-dialog crm-customer-dialog" aria-labelledby="crm-customer-dialog-title" onCancel={event => { event.preventDefault(); if (!pending.current) onClose() }}>
    <header className="dialog-head"><h2 id="crm-customer-dialog-title">{profile?'编辑客户资料':'新增客户'}</h2><button type="button" className="icon-button" aria-label={profile?'关闭编辑客户':'关闭新增客户'} disabled={busy} onClick={onClose}><Icon name="close" /></button></header>
    <form onSubmit={event => void submit(event)}><div className="dialog-body">
      {[{title:'基本信息',indices:[0,1,2,3,4,5,6]},{title:'会员详情',indices:[8,7,9]}].map(group=><fieldset key={group.title} className="field-grid customer-profile-fields" disabled={busy||blocked}><legend>{group.title}</legend>
        {group.indices.filter(index=>(index!==7&&index!==9)||isMember==='true').map(index=>{const label=customerImportHeaders[index];return <label key={label}><span className="customer-field-caption">{label}{(index<3||index===5)&&<span className="required" aria-hidden="true"> *</span>}</span>
          {index===1?<Select label={label} value={type} onChange={setType} options={Object.entries(customerTypes).map(([value,label])=>({value,label}))}/>
            :index===2?<Select label={label} value={source} disabled={!!profile} onChange={setSource} options={Object.entries(customerSources).map(([value,label])=>({value,label}))}/>
            :index===8?<Select label={label} value={isMember} onChange={value=>{setIsMember(value);if(value==='false'){setExpiry('');setMembershipNumber('')}}} options={Object.entries(membershipStatuses).map(([value,label])=>({value,label}))}/>
            :index===7?<input aria-label={label} name={label} value={membershipNumber} onChange={event=>setMembershipNumber(event.target.value)} maxLength={128}/>
            :index===9?<DateField label={label} value={expiry} onChange={setExpiry}/>
            :<input aria-label={label} name={label} readOnly={!!profile&&index===3} defaultValue={profile?index===0?profile.name:index===3?profile.sourceCustomerId:String(profile.details[['','','','','contactName','phone','email','membershipNumber'][index]]??''):undefined} required={index===0||index===5} type={index===6?'email':'text'} maxLength={index===6?254:128} inputMode={index===5?'tel':undefined} pattern={index===5?'[0-9]{11}':undefined} title={index===5?'联系电话须为 11 位数字':undefined} placeholder={index===3?'留空自动生成':undefined}/>}
        </label>})}
      </fieldset>)}

      {!profile&&<p className="customer-profile-note">创建后保持未分配</p>}
      {error && <p className="error-message" role="alert">{error}</p>}
    </div><footer className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button><button type="submit" className="button primary" disabled={busy||blocked}>{busy ? '正在保存…' : profile?'保存资料':'创建客户'}</button></footer></form>
  </dialog>
}
