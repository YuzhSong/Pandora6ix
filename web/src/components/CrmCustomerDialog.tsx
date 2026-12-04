import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { apiClient } from '../api/config.ts'
import { createCrmCustomer } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportHeaders, customerSources, customerTypes, membershipStatuses, validateCustomerImportRows } from '../data/customerImport.ts'
import type { OrgUnit, Person } from '../data/types.ts'
import { DatePicker } from './DateRangePicker.tsx'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'

const fieldOptions: Record<number, Record<string, string>> = { 1: customerTypes, 2: customerSources, 9: membershipStatuses }
const fieldLengths = [128, 0, 0, 128, 128, 32, 254, 128, 128]

export function CrmDepartmentSelect({ departments, value, onChange, disabled }: {
  departments: OrgUnit[]; value: string; onChange: (value: string) => void; disabled?: boolean
}) {
  return <Select label="归属部门" value={value} onChange={onChange} disabled={disabled}
    options={[{ value: '', label: '未分配部门' }, ...departments.map(unit => ({ value: unit.id, label: unit.name }))]} />
}

export function CrmOwnerSelect({ people, value, onChange, disabled, current, label = '客户负责人' }: {
  people: Person[]; value: string; onChange: (value: string) => void; disabled?: boolean; current?: { id: string; name: string }; label?: string
}) {
  const options = people.filter(person => person.status !== 'DISABLED' && person.employmentStatus !== 'DEPARTED')
    .map(person => ({ value: person.id, label: `${person.displayName}（${person.loginName}）` }))
  if (current && !options.some(option => option.value === current.id)) options.unshift({ value: current.id, label: current.name })
  return <Select label={label} value={value} onChange={onChange} disabled={disabled}
    options={[{ value: '', label: '请选择员工' }, ...options]} />
}

export function CrmCustomerDialog({ departments, people, onClose, onCreated }: { departments: OrgUnit[]; people: Person[]; onClose: () => void; onCreated: (id: string) => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [choices, setChoices] = useState<Record<string, string>>({})
  const setChoice = (label: string, value: string) => setChoices(current => ({ ...current, [label]: value }))

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    const form = new FormData(event.currentTarget)
    const cells = customerImportHeaders.map(label => choices[label] ?? String(form.get(label) ?? ''))
    const [{ command, error: issue }] = validateCustomerImportRows([{ rowNumber: 2, cells }])
    if (!command) {
      setError(issue ?? '请检查客户资料。')
      return
    }
    const { name, customerType, source, sourceCustomerId, details } = command
    const departmentId = choices.departmentId || undefined
    pending.current = true
    setBusy(true)
    setError('')
    try {
      onCreated(await createCrmCustomer(apiClient, { name, customerType, source, sourceCustomerId, details, departmentId, ownerUserId: choices.ownerUserId || undefined }))
    } catch (reason) {
      setError(reason instanceof ApiError && (reason.status === 0 || reason.status >= 500 || reason.code === 'INVALID_RESPONSE')
        ? '无法确认创建结果，请先在客户档案中按来源客户编号核对。'
        : errorMessage(reason))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  return <dialog ref={dialog} className="editor-dialog crm-customer-dialog" aria-labelledby="crm-customer-dialog-title" onCancel={event => {
    event.preventDefault()
    if (!pending.current) onClose()
  }}>
    <div className="dialog-head">
      <h2 id="crm-customer-dialog-title">新增客户</h2>
      <button type="button" className="icon-button" aria-label="关闭新增客户" disabled={busy} onClick={onClose}><Icon name="close" /></button>
    </div>
    <form onSubmit={event => void submit(event)}>
      <div className="dialog-body">
        <fieldset className="field-grid" disabled={busy}>
          {customerImportHeaders.map((label, index) => {
            const options = fieldOptions[index]
            const required = index < 4
            const type = index === 5 ? 'tel' : index === 6 ? 'email' : 'text'
            return <label key={label}>
              <span>{label}{required && <span className="required" aria-hidden="true"> *</span>}</span>
              {options ? <Select label={label} required={required} disabled={busy} value={choices[label] ?? ''} onChange={value => setChoice(label, value)}
                options={[{ value: '', label: '请选择' }, ...Object.entries(options).map(([value, label]) => ({ value, label }))]} />
                : index === 10 ? <DatePicker label={label} value={choices[label] ?? ''} disabled={busy} onChange={value => setChoice(label, value)} />
                : <input name={label} type={type} required={required} maxLength={fieldLengths[index]} autoFocus={index === 0}
                aria-describedby={index === 3 ? 'crm-source-number-help' : undefined} />}
              {index === 3 && <small id="crm-source-number-help">填写来源系统的客户编号。没有现成编号时可自定义，同一来源内须唯一。</small>}
            </label>
          })}
          <label><span>归属部门</span><CrmDepartmentSelect value={choices.departmentId ?? ''} disabled={busy}
            onChange={value => setChoice('departmentId', value)} departments={departments} /></label>
          <label><span>客户负责人</span><CrmOwnerSelect people={people} value={choices.ownerUserId ?? ''} disabled={busy}
            onChange={value => setChoice('ownerUserId', value)} /></label>
        </fieldset>
        {error && <p className="error-message" role="alert">{error}</p>}
      </div>
      <div className="dialog-footer">
        <button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button>
        <button type="submit" className="button primary" disabled={busy}>{busy ? '正在创建…' : '创建客户'}</button>
      </div>
    </form>
  </dialog>
}
