import { useEmployeeLabel } from '../CrmPeopleContext.ts'
import { useDeferredValue, useEffect, useId, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { apiClient } from '../../api/config.ts'
import { errorMessage } from '../../api/feedback.ts'
import { Icon } from '../Icon.tsx'

import { crmPath, useCrmQuery } from './api.ts'
import type { Labels, Person, Row } from './api.ts'

export function RequestState({ error, loading }: { error?: string; loading: boolean }) {
  if (error) return <p className="error-message" role="alert">{error}</p>
  if (loading) return <p role="status">正在加载…</p>
  return null
}

export function Options({ labels }: { labels: Labels }) {
  return Object.entries(labels).map(([value, label]) => <option key={value} value={value}>{label}</option>)
}

export function PersonPicker({ people, value, name = 'ownerUserId', required = true, onSelect }: {
  people: Person[]; value?: Person; name?: string; required?: boolean; onSelect?: (id: string) => void
}) {
  const employeeLabel=useEmployeeLabel()
  return <select className="employee-native-select" name={name} defaultValue={value?.id || ''} required={required} onChange={event => onSelect?.(event.target.value)}>
    <option value="">请选择员工</option>
    {value && !people.some(person => person.id === value.id) && <option value={value.id}>{employeeLabel(value)}</option>}
    {people.map(person => <option key={person.id} value={person.id}>{employeeLabel(person)}</option>)}
  </select>
}

export function Detail({ values }: { values: [string, ReactNode][] }) {
  return <dl className="crm-detail">{values.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value || '—'}</dd></div>)}</dl>
}

export function CrmDialog({ title, children, onClose, busy = false, wide = false, headerAction, className = '' }: {
  title: string; children: ReactNode; onClose: () => void; busy?: boolean; wide?: boolean; headerAction?: ReactNode; className?: string
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  useEffect(() => {
    const focus = document.activeElement as HTMLElement | null
    ref.current?.showModal()
    return () => focus?.focus()
  }, [])
  return <dialog className={`confirm-dialog crm-dialog${wide ? ' crm-dialog-wide' : ''}${className ? ' ' + className : ''}`} ref={ref} aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); if (!busy) onClose() }}>
    {wide ? <>
      <header className="dialog-head">
        <div className="crm-dialog-header-actions">
          <h2 id={titleId}>{title}</h2>
          {headerAction}
        </div>
        <button type="button" className="icon-button" aria-label="关闭" disabled={busy} onClick={onClose}><Icon name="close" /></button>
      </header>
      <div className="dialog-body">{children}</div>
    </> : <div className="dialog-body"><h2 id={titleId}>{title}</h2>{children}</div>}
  </dialog>
}

export function RecordForm<T extends Row>({ path, current, title, children, onClose, onSaved, values, save, inline = false, dialogClassName }: {
  path: string; current?: T; title: string; children: ReactNode; onClose: () => void; onSaved: (record: T) => void;
  values?: (form: FormData) => Record<string, unknown>
  save?: (form: FormData) => Promise<T>
  inline?: boolean
  dialogClassName?: string
}) {
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    const data = new FormData(event.currentTarget)
    pending.current = true
    setBusy(true)
    setError('')
    try {
      if (save) { onSaved(await save(data)); return }
      const body = values ? values(data) : Object.fromEntries(data)
      if (current) body.version = current.version
      const saved = await apiClient.request<T>(crmPath(path + (current ? '/' + current.id : '')), {
        method: current ? 'PUT' : 'POST', body,
      })
      onSaved(saved)
    } catch (cause) {
      setError(errorMessage(cause))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }
  const form = <form aria-label={title} onSubmit={event => void submit(event)}>
      <fieldset className="crm-fields" disabled={busy}>{children}</fieldset>
      {error && <p className="error-message" role="alert">{error}</p>}
      <div className="crm-actions">
        <button type="button" className="button secondary" onClick={onClose} disabled={busy}>取消</button>
        <button className="button primary" disabled={busy}>{busy ? '保存中…' : '保存'}</button>
      </div>
    </form>
  return inline ? form : <CrmDialog title={title} onClose={onClose} busy={busy} className={dialogClassName}>{form}</CrmDialog>
}

export function RecordTable<T extends Row>({ columns, rows, onOpen, directory = false }: {
  columns: { label: string; value: (row: T) => ReactNode }[]; rows: T[]; onOpen?: (id: string) => void; directory?: boolean
}) {
  if (directory && !rows.length) return <div className="empty-state" role="status"><p>没有符合条件的合同。</p></div>
  if (!rows.length) return <p className="crm-empty">没有符合条件的记录。</p>
  return <div className={directory ? 'personnel-table-scroll' : 'crm-table'} {...(directory ? { tabIndex: 0, role: 'region', 'aria-label': '合同列表，可横向滚动' } : {})}><table className={directory ? 'personnel-table' : undefined}>
    <thead><tr>{columns.map(column => <th key={column.label} scope="col">{column.label}</th>)}{onOpen && <th scope="col">操作</th>}</tr></thead>
    <tbody>{rows.map(row => <tr key={row.id}>
      {columns.map(column => <td key={column.label}>{column.value(row) ?? '—'}</td>)}
      {onOpen && <td><button className={directory ? 'text-button' : 'button secondary'} onClick={() => onOpen(row.id)}>查看</button></td>}
    </tr>)}</tbody>
  </table></div>
}

export function Pagination({ offset, onChange, count }: { offset: number; onChange: (offset: number) => void; count?: number }) {
  if (!offset && count !== 100) return null
  return <div className="crm-actions"><button className="button secondary" disabled={!offset} onClick={() => onChange(offset - 100)}>上一页</button>
    <span>第 {offset / 100 + 1} 页</span>
    <button className="button secondary" disabled={count !== 100} onClick={() => onChange(offset + 100)}>下一页</button></div>
}

export function CustomerPicker({ current }: { current?: { customerId: string; customerName: string } }) {
  const [search, setSearch] = useState('')
  const [selection, setSelection] = useState(current)
  const options = useCrmQuery<{ id: string; name: string }[]>(crmPath('customers', { q: useDeferredValue(search) }))
  return <div className="crm-picker">
    <label>搜索客户<input type="search" value={search} onChange={event => setSearch(event.target.value)} /></label>
    <label>关联客户<select name="customerId" required value={selection?.customerId || ''}
      onChange={event => {
        const customerId = event.target.value
        setSelection(customerId ? { customerId, customerName: event.target.selectedOptions[0].text } : undefined)
      }}>
      <option value="">请选择客户</option>
      {selection && !options.data?.some(row => row.id === selection.customerId) && <option value={selection.customerId}>{selection.customerName}</option>}
      {options.data?.map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
    </select></label>
    <RequestState error={options.error} loading={!options.data} />
  </div>
}
