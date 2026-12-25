import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/config.ts'
import { ApiError } from '../api/client.ts'
import { changeCrmContacts, readCrmContacts, readCrmDetails } from '../api/crmCustomers.ts'
import type { CrmContactEntry } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import type { ServicePerson } from '../api/customerService.ts'
import { canonicalCustomerGrants, customerGrantGroups } from '../data/customerVisibleFields.ts'
import { Icon } from './Icon.tsx'

interface ContactDraft extends CrmContactEntry {
  expiresLocal: string
}

function toLocalInput(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return ''
  const offset = date.getTimezoneOffset() * 60000
  return new Date(date.getTime() - offset).toISOString().slice(0, 16)
}

function toIso(local: string): string | null {
  if (!local || !Number.isFinite(Date.parse(local))) return null
  return new Date(local).toISOString()
}

export function CustomerAllocationDialog({ id, name, people, onClose, onSaved, onContinue }: {
  id: string; name: string; people: ServicePerson[]; profile: Awaited<ReturnType<typeof readCrmDetails>>;
  onContinue?: () => void; onClose: () => void; onSaved: (message: string) => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const [drafts, setDrafts] = useState<ContactDraft[]>([])
  const [selected, setSelected] = useState('')
  const [instruction, setInstruction] = useState('')
  const [fields, setFields] = useState<string[]>([])
  const [expires, setExpires] = useState('')
  const [loaded, setLoaded] = useState<{ id: string; version: number } | null>(null)
  const expectedVersion = loaded?.id === id ? loaded.version : null
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => {
    const element = dialog.current; element?.showModal()
    let active = true
    void (async () => {
      try {
        const view = await readCrmContacts(apiClient, id)
        if (!active) return
        setLoaded({ id, version: view.version })
        setDrafts(view.items.map(item => ({ ...item, visibleFields: canonicalCustomerGrants(item.visibleFields), expiresLocal: toLocalInput(item.ownerExpiresAt) })))
      } catch (cause) {
        if (active) setError(errorMessage(cause))
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { element?.close(); active = false }
  }, [id])
  const availablePeople = people.filter(p => p.status !== 'DISABLED' && p.employmentStatus !== 'DEPARTED')
  function toggleSelection(employeeId: string) {
    if (error) setError('')
    if (employeeId === selected) { setSelected(''); return }
    const existing = drafts.find(d => d.userId === employeeId)
    if (existing) {
      setSelected(employeeId)
      setInstruction(existing.serviceInstruction)
      setFields(existing.visibleFields)
      setExpires(existing.expiresLocal)
    } else {
      setSelected(employeeId)
      setInstruction('')
      setFields([])
      setExpires('')
    }
  }
  function addOrUpdate() {
    if (!selected) return
    const iso = toIso(expires)
    if (!iso || Date.parse(iso) <= Date.now()) { setError('请选择未来的联系人有效期。'); return }
    if (!instruction.trim()) { setError('服务说明为必填内容。'); return }
    const entry: ContactDraft = { userId: selected, visibleFields: fields, serviceInstruction: instruction.trim(),
      ownerExpiresAt: iso, expiresLocal: expires }
    setDrafts(previous => [...previous.filter(d => d.userId !== selected), entry])
    setSelected(''); setInstruction(''); setFields([]); setExpires(''); setError('')
  }
  async function save(continueAfter = false) {
    if (pending.current || loading || expectedVersion === null) return
    if (selected) { setError('请先保存当前联系人的服务说明与有效期。'); return }
    pending.current = true; setBusy(true); setError('')
    try {
      await changeCrmContacts(apiClient, id, expectedVersion, drafts.map(({ expiresLocal: _local, ...entry }) => entry))
      onSaved(drafts.length ? '已保存多联系人分配与授权。' : '已撤销全部联系人分配。')
      if (continueAfter) onContinue?.()
    } catch (cause) {
      if (cause instanceof ApiError && (cause.status === 409 || cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')) {
        onSaved('请核对最新分配结果后再操作。')
      } else setError(errorMessage(cause))
    } finally { pending.current = false; setBusy(false) }
  }
  return <dialog ref={dialog} className="editor-dialog customer-allocation-dialog" aria-labelledby="customer-allocation-title" onCancel={event => { event.preventDefault(); if (!pending.current) onClose() }}>
    <header className="dialog-head"><h2 id="customer-allocation-title">分配联系人 · {name}</h2>
      <button className="icon-button" type="button" aria-label="关闭分配" disabled={busy} onClick={onClose}><Icon name="close" /></button></header>
    <div className="dialog-body">
      {loading ? <p role="status">正在加载联系人…</p> : <>
        <h3>已分配联系人（{drafts.length}）</h3>
        {drafts.length === 0 ? <p role="status">尚未分配联系人</p> : <ul className="allocation-contact-list">
          {drafts.map(draft => <li key={draft.userId}>
            <button type="button" className="button secondary" disabled={busy}
              onClick={() => toggleSelection(draft.userId)}>
              {people.find(p => p.id === draft.userId)?.displayName ?? draft.userId} · 编辑
            </button>
            <button type="button" className="button secondary" disabled={busy}
              onClick={() => setDrafts(previous => previous.filter(d => d.userId !== draft.userId))}>移除</button>
          </li>)}
        </ul>}
        <h3>{selected ? '编辑联系人' : '新增联系人'}</h3>
        <label className="allocation-recipient">联系人
          <select value={selected} disabled={busy} onChange={event => toggleSelection(event.target.value)} aria-label="选择联系人">
            <option value="">请选择员工</option>
            {availablePeople.map(person => <option key={person.id} value={person.id}>{person.displayName}</option>)}
          </select>
        </label>
        {selected && <>
          <label>有效期至<input type="datetime-local" required value={expires} disabled={busy} onChange={event => setExpires(event.target.value)} /></label>
          <label className="allocation-instruction">服务说明<textarea value={instruction} maxLength={2000} disabled={busy}
            onChange={event => setInstruction(event.target.value)} placeholder="必填" /></label>
          <h3>员工可见信息</h3>
          <div className="allocation-presets"><button type="button" className="button secondary" disabled={busy} onClick={() => setFields([])}>仅服务说明</button>
            <button type="button" className="button secondary" disabled={busy} onClick={() => setFields(['phone','email','records:followups'])}>联系客户</button>
            <button type="button" className="button secondary" disabled={busy} onClick={() => setFields(['phone','mall:收货人','mall:手机号','mall:收货地址','mall:商品信息','mall:快递公司','mall:快递单号'])}>配送服务</button></div>
          {customerGrantGroups.map(group => <fieldset className="allocation-grant-group" disabled={busy} key={group.title}><legend>{group.title}</legend>
            {group.fields.map(([key,label]) => <label key={key}><input type="checkbox" checked={fields.includes(key)}
              onChange={event => setFields(previous => event.target.checked ? [...previous,key] : previous.filter(field => field !== key))} />{label}</label>)}
          </fieldset>)}
          <button type="button" className="button secondary" disabled={busy} onClick={addOrUpdate}>加入分配</button>
        </>}
      </>}
      {error && <p role="alert" className="error-message">{error}</p>}
    </div>
    <footer className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button>
      {onContinue&&<button className="button secondary" type="button" disabled={busy || loading || expectedVersion === null || !!selected} onClick={()=>void save(true)}>保存并继续</button>}
      <button className="button primary" type="button" disabled={busy || loading || expectedVersion === null || !!selected} onClick={()=>void save()}>{busy ? '正在保存…' : drafts.length ? '确认分配' : '撤销全部分配'}</button></footer>
  </dialog>
}
