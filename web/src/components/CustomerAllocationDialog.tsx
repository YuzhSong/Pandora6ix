import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/config.ts'
import { ApiError } from '../api/client.ts'
import { changeCrmOwner, readCrmDetails } from '../api/crmCustomers.ts'
import { errorMessage } from '../api/feedback.ts'
import type { ServicePerson } from '../api/customerService.ts'
import { canonicalCustomerGrants, customerGrantGroups } from '../data/customerVisibleFields.ts'
import { CrmOwnerSelect } from './CrmCustomerDialog.tsx'
import { Icon } from './Icon.tsx'

export function CustomerAllocationDialog({ id, name, people, profile, onClose, onSaved, onContinue }: {
  id: string; name: string; people: ServicePerson[]; profile: Awaited<ReturnType<typeof readCrmDetails>>;
  onContinue?:()=>void; onClose: () => void; onSaved: (message: string) => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const [owner, setOwner] = useState(profile.ownerUserId ?? '')
  const [fields, setFields] = useState(() => canonicalCustomerGrants(profile.visibleFields))
  const [instruction, setInstruction] = useState(profile.serviceInstruction)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => { const element = dialog.current; element?.showModal(); return () => element?.close() }, [])
  async function save(continueAfter=false) {
    if (pending.current) return
    pending.current = true; setBusy(true); setError('')
    try {
      await changeCrmOwner(apiClient, id, owner || null, profile.version, owner ? fields : [], instruction)
      onSaved(owner ? '已保存服务分配与可见信息。' : '已撤销服务分配。');if(continueAfter)onContinue?.()
    } catch (cause) {
      if (cause instanceof ApiError && (cause.status === 409 || cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')) {
        onSaved('请核对最新分配结果后再操作。')
      } else setError(errorMessage(cause))
    } finally { pending.current = false; setBusy(false) }
  }
  return <dialog ref={dialog} className="editor-dialog customer-allocation-dialog" aria-labelledby="customer-allocation-title" onCancel={event => { event.preventDefault(); if (!pending.current) onClose() }}>
    <header className="dialog-head"><h2 id="customer-allocation-title">{profile.ownerUserId ? '调整分配与授权' : '分配与授权'} · {name}</h2>
      <button className="icon-button" type="button" aria-label="关闭分配" disabled={busy} onClick={onClose}><Icon name="close" /></button></header>
    <form onSubmit={event => { event.preventDefault(); void save() }}>
      <div className="dialog-body">
        <label className="allocation-recipient">服务员工<CrmOwnerSelect people={people} value={owner} disabled={busy} label="服务员工" onChange={value => { if(value===owner)return; setOwner(value); setFields([]); setInstruction('') }}
          current={profile.ownerUserId && profile.ownerName ? {id:profile.ownerUserId,name:profile.ownerName} : undefined} /></label>
        {owner ? <>
          <label className="allocation-instruction">本次服务说明<textarea value={instruction} maxLength={2000} disabled={busy} placeholder="例如：联系会员确认本次活动的参与时间" onChange={event => setInstruction(event.target.value)} /></label>
          <h3>员工可以查看什么</h3><p>用户名称和服务说明默认可见，其他信息按需勾选。</p>
          <div className="allocation-presets"><button type="button" className="button secondary" disabled={busy} onClick={() => setFields([])}>仅服务说明</button>
            <button type="button" className="button secondary" disabled={busy} onClick={() => setFields(['phone','email','records:followups'])}>联系客户</button>
            <button type="button" className="button secondary" disabled={busy} onClick={() => setFields(['phone','mall:收货人','mall:收货地址','mall:商品信息','mall:快递公司','mall:快递单号'])}>配送服务</button></div>
          {customerGrantGroups.map(group => <fieldset className="allocation-grant-group" disabled={busy} key={group.title}><legend>{group.title}</legend>
            {group.fields.map(([key,label]) => <label key={key}><input type="checkbox" checked={fields.includes(key)} onChange={event => setFields(previous => event.target.checked ? [...previous,key] : previous.filter(field => field !== key))} />{label}</label>)}
          </fieldset>)}
          <p className="allocation-summary" role="status">已选择 {fields.length} 项附加信息</p>
        </> : <p>当前未选择员工。{profile.ownerUserId ? '保存后将撤销原员工的访问权限。' : '客户继续保留在公共档案中，不分配给员工。'}</p>}
        {error && <p role="alert" className="error-message">{error}</p>}
      </div>
      <footer className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button>
        {onContinue&&owner&&<button className="button secondary" type="button" disabled={busy||!fields.includes('records:followups')} onClick={()=>void save(true)}>保存并安排联系</button>}
        <button className="button primary" type="submit" disabled={busy || !owner && !profile.ownerUserId}>{busy ? '正在保存…' : owner ? '确认分配与授权' : '确认撤销分配'}</button></footer>
    </form>
  </dialog>
}
