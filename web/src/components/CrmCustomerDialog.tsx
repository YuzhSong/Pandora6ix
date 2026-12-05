import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { apiClient } from '../api/config.ts'
import { createCrmCustomer } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerSources, customerTypes, validateCustomerImportRows } from '../data/customerImport.ts'
import { groupMallRows, mallHeaders } from '../data/mallCustomerImport.ts'
import type { Person } from '../data/types.ts'
import { DatePicker } from './DateRangePicker.tsx'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'

export function CrmOwnerSelect({ people, value, onChange, disabled, current, label = '服务员工' }: {
  people: Person[]; value: string; onChange: (value: string) => void; disabled?: boolean; current?: { id: string; name: string }; label?: string
}) {
  const options = people.filter(person => person.status !== 'DISABLED' && person.employmentStatus !== 'DEPARTED')
    .map(person => ({ value: person.id, label: `${person.displayName}（${person.loginName}）` }))
  if (current && !options.some(option => option.value === current.id)) options.unshift({ value: current.id, label: current.name })
  return <Select label={label} value={value} onChange={onChange} disabled={disabled}
    options={[{ value: '', label: '未分配（撤销分配）' }, ...options]} />
}

export function CrmCustomerDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (id: string) => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [expiry, setExpiry] = useState('')
  const [type, setType] = useState('PERSONAL')
  const [source, setSource] = useState('MALL')
  useEffect(() => { const element = dialog.current; element?.showModal(); return () => element?.close() }, [])
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    const form = new FormData(event.currentTarget)
    pending.current = true; setBusy(true); setError('')
    try {
      const records = await groupMallRows([{ rowNumber:2, values:mallHeaders.map(label => label === '会员到期日' ? expiry : String(form.get(label) ?? '')),
        extras:{ '客户类型':type, '来源':source, '会员编号':String(form.get('会员编号') ?? ''), '会员等级':String(form.get('会员等级') ?? ''), '邮箱':String(form.get('邮箱') ?? '') } }])
      const [row] = validateCustomerImportRows(records)
      if (!row.command || row.error) throw new Error(row.error ?? '请检查客户资料。')
      const {rowNumber: _rowNumber,...command} = row.command
      onCreated(await createCrmCustomer(apiClient,command))
    } catch (cause) {
      setError(cause instanceof ApiError && (cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')
        ? '无法确认创建结果，请先在客户档案中核对。' : errorMessage(cause))
    } finally { pending.current = false; setBusy(false) }
  }
  return <dialog ref={dialog} className="editor-dialog crm-customer-dialog" aria-labelledby="crm-customer-dialog-title" onCancel={event => { event.preventDefault(); if (!pending.current) onClose() }}>
    <header className="dialog-head"><h2 id="crm-customer-dialog-title">新增客户</h2><button type="button" className="icon-button" aria-label="关闭新增客户" disabled={busy} onClick={onClose}><Icon name="close" /></button></header>
    <form onSubmit={event => void submit(event)}><div className="dialog-body">
      <fieldset className="field-grid" disabled={busy}><legend>会员信息</legend>
        <label>客户类型<Select label="客户类型" value={type} disabled={busy} onChange={setType} options={Object.entries(customerTypes).map(([value,label])=>({value,label}))} /></label>
        <label>来源<Select label="来源" value={source} disabled={busy} onChange={setSource} options={Object.entries(customerSources).map(([value,label])=>({value,label}))} /></label>
        {['会员编号','会员等级','邮箱'].map(label => <label key={label}>{label}<input name={label} type={label === '邮箱' ? 'email' : 'text'} maxLength={label === '邮箱' ? 254 : 128} /></label>)}
        {mallHeaders.slice(1,7).map(label => <label key={label}>{label}{label === '用户名称' && <span className="required"> *</span>}
          {label === '会员到期日' ? <DatePicker label={label} value={expiry} disabled={busy} onChange={setExpiry} /> : label === '会员备注' ? <textarea name={label} maxLength={4000} /> : <input name={label} required={label === '用户名称'} maxLength={label === '用户名称' ? 128 : 4000} />}
        </label>)}
      </fieldset>
      <details className="customer-order-entry"><summary>订单、联系与物流信息（可选）</summary><fieldset className="field-grid" disabled={busy}>
        {[mallHeaders[0],...mallHeaders.slice(7)].map(label => <label key={label}>{label}<input name={label} maxLength={4000} /></label>)}
      </fieldset></details>
      <p>创建后保持未分配。需要员工服务时，再单独选择员工和可见信息。</p>
      {error && <p className="error-message" role="alert">{error}</p>}
    </div><footer className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button><button type="submit" className="button primary" disabled={busy}>{busy ? '正在创建…' : '创建客户'}</button></footer></form>
  </dialog>
}
