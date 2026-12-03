import { Fragment, useEffect, useRef, useState } from 'react'
import { changeCrmDepartment, changeCrmOwner, crmDetailFields, readCrmCustomers, readCrmDetails, unassignedCrmDepartment } from '../api/crmCustomers.ts'
import type { CrmDetails } from '../api/crmCustomers.ts'
import { ApiError } from '../api/client.ts'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerSources, customerTypes, membershipStatuses } from '../data/customerImport.ts'
import { logTime } from '../data/operationHistory.ts'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmCustomerDialog, CrmDepartmentSelect, CrmOwnerSelect } from './CrmCustomerDialog.tsx'
import { DepartmentGroup } from './DepartmentGroup.tsx'
import { Icon } from './Icon.tsx'
import './customerImport.css'

function CustomerProfileDetails({ id, departments, people, onChanged }: { id: string; departments: OrgUnit[]; people: Person[]; onChanged: (notice: string) => void }) {
  const [profile, setProfile] = useState<Awaited<ReturnType<typeof readCrmDetails>> | null>(null)
  const [departmentId, setDepartmentId] = useState('')
  const [ownerUserId, setOwnerUserId] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [reload, setReload] = useState(0)
  const pending = useRef(false)
  useEffect(() => {
    const controller = new AbortController()
    void readCrmDetails(apiClient, id, controller.signal).then(value => {
      if (!controller.signal.aborted) {
        setProfile(value)
        setDepartmentId(value.departmentId ?? '')
        setOwnerUserId(value.ownerUserId ?? '')
      }
    }).catch(reason => { if (!controller.signal.aborted) setError(errorMessage(reason)) })
    return () => controller.abort()
  }, [id, reload])

  async function saveChange(field: 'department' | 'owner') {
    if (!profile || pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    try {
      if (field === 'owner') {
        await changeCrmOwner(apiClient, id, ownerUserId, profile.version)
        onChanged('已保存客户负责人。')
      } else {
        await changeCrmDepartment(apiClient, id, departmentId || null, profile.version)
        onChanged('已保存客户归属部门。')
      }
    } catch (reason) {
      if (reason instanceof ApiError && (reason.code === 'VERSION_CONFLICT' || reason.code === 'INVALID_RESPONSE' || reason.status === 0 || reason.status >= 500)) {
        setProfile(null)
        setReload(value => value + 1)
        setError('请核对最新的客户资料后重试。')
      } else setError(errorMessage(reason))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  if (!profile) return error ? <p role="alert">{error}</p> : <p role="status">正在加载客户详情…</p>
  return <>
    <dl className="detail-grid">{(Object.keys(crmDetailFields) as (keyof CrmDetails)[]).map(key => {
      const value = profile.details[key]
      return <div key={key}><dt>{crmDetailFields[key]}</dt><dd>{key === 'membershipStatus' && value ? membershipStatuses[value as keyof typeof membershipStatuses] ?? value : value || '—'}</dd></div>
    })}</dl>
    <form className="crm-department-editor" onSubmit={event => { event.preventDefault(); void saveChange('department') }}>
      <label>归属部门 <CrmDepartmentSelect value={departmentId} disabled={busy} onChange={setDepartmentId} departments={departments} /></label>
      <button className="button secondary" type="submit" disabled={busy || (departmentId || null) === profile.departmentId}>{busy ? '正在保存…' : '保存部门'}</button>
    </form>
    <form className="crm-department-editor" onSubmit={event => { event.preventDefault(); void saveChange('owner') }}>
      <label>客户负责人 <CrmOwnerSelect people={people} value={ownerUserId} disabled={busy} onChange={setOwnerUserId}
        current={profile.ownerUserId && profile.ownerName ? { id: profile.ownerUserId, name: profile.ownerName } : undefined} /></label>
      <button className="button secondary" type="submit" disabled={busy || !ownerUserId || ownerUserId === profile.ownerUserId}>保存负责人</button>
    </form>
    {error && <p className="error-message" role="alert">{error}</p>}
  </>
}

interface ResultsProps {
  keyword: string
  refreshKey: object
  departments: OrgUnit[]
  people: Person[]
  onChanged: (notice: string) => void
  initialSelected?: string | null
  departmentId?: string
}

function CustomerResults({ keyword, refreshKey, departments, people, onChanged, initialSelected, departmentId }: ResultsProps) {
  const [cursors, setCursors] = useState<(string | null)[]>([null])
  const [result, setResult] = useState<{ cursors: typeof cursors; refreshKey: object; page?: Awaited<ReturnType<typeof readCrmCustomers>>; error?: string } | null>(null)
  const [selected, setSelected] = useState(initialSelected ?? null)
  const current = result?.cursors === cursors && result.refreshKey === refreshKey ? result : null
  const page = current?.page
  useEffect(() => {
    const controller = new AbortController()
    void readCrmCustomers(apiClient, keyword, cursors.at(-1) ?? null, controller.signal, departmentId).then(page => {
      if (!controller.signal.aborted) setResult({ cursors, refreshKey, page })
    }).catch(reason => {
      if (!controller.signal.aborted) setResult({ cursors, refreshKey, error: errorMessage(reason) })
    })
    return () => controller.abort()
  }, [cursors, departmentId, keyword, refreshKey])

  function showPage(next: typeof cursors) {
    setSelected(null)
    setCursors(next)
  }

  if (!current) return <div className="empty-state" role="status"><p>正在加载客户档案…</p></div>
  if (current.error) return <div className="empty-state">
    <p role="alert">{current.error}</p>
    <button className="button secondary" type="button" onClick={() => showPage([null])}>重新加载第一页</button>
  </div>
  if (!page) return null
  const showDepartment = departmentId === undefined
  return <>
    {page.items.length === 0 ? <div className="empty-state" role="status">
      <p>{keyword ? '没有找到匹配的客户。' : '暂无客户档案。'}</p>
    </div> : <div className="personnel-table-scroll">
      <table className="personnel-table crm-customer-table">
        <thead><tr>{['客户名称', '客户类型', '来源', '来源客户编号', '客户负责人', ...(showDepartment ? ['归属部门'] : []), '创建时间'].map(label => <th scope="col" key={label}>{label}</th>)}</tr></thead>
        <tbody>{page.items.map(item => <Fragment key={item.id}><tr>
          <td><button type="button" className="text-button" aria-expanded={selected === item.id} onClick={() => setSelected(selected === item.id ? null : item.id)}>{item.name}</button></td>
          <td>{customerTypes[item.customerType]}</td>
          <td>{customerSources[item.source]}</td>
          <td>{item.sourceCustomerId}</td>
          <td>{item.ownerName ?? '未分配'}</td>
          {showDepartment && <td>{departments.find(unit => unit.id === item.departmentId)?.name ?? '未分配部门'}</td>}
          <td><time dateTime={item.createdAt}>{logTime(item.createdAt)}</time></td>
        </tr>{selected === item.id && <tr><td colSpan={showDepartment ? 7 : 6}><CustomerProfileDetails id={item.id} departments={departments} people={people} onChanged={onChanged} /></td></tr>}</Fragment>)}</tbody>
      </table>
    </div>}
    {(page.items.length > 0 || cursors.length > 1) && <div className="table-footer">
      <span role="status">第 {cursors.length} 页 · 本页 {page.items.length} 条</span>
      <div className="pagination crm-customer-pagination" aria-label="客户档案分页">
        <button type="button" disabled={cursors.length === 1} onClick={() => showPage(cursors.slice(0, -1))}>上一页</button>
        <button type="button" disabled={page.nextCursor === null || cursors.includes(page.nextCursor)} onClick={() => showPage([...cursors, page.nextCursor])}>下一页</button>
      </div>
    </div>}
  </>
}

export function CrmCustomersPage({ refreshKey, units, people }: { refreshKey: object; units: OrgUnit[]; people: Person[] }) {
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [view, setView] = useState<'list' | 'department'>('list')
  const [revision, setRevision] = useState(0)
  const [createdId, setCreatedId] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const [notice, setNotice] = useState('')
  const departments = units.filter(unit => unit.kind === 'DEPARTMENT').sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
  const results = { keyword, refreshKey, departments, people, onChanged(message: string) {
    setCreatedId(null)
    setNotice(message)
    setRevision(value => value + 1)
  } }

  function search(text: string) {
    setCreatedId(null)
    setKeyword(text)
    setRevision(value => value + 1)
  }

  return <section className="panel" aria-labelledby="crm-customers-title">
    <div className="panel-heading">
      <h2 id="crm-customers-title">客户档案</h2>
      <div className="customer-import-actions">
        <a className="button secondary" href="#customer-import">批量导入</a>
        <button className="button primary" type="button" onClick={() => { setNotice(''); setAdding(true) }}>新增客户</button>
      </div>
    </div>
    <div className="crm-directory-toolbar">
      <form className="filters" role="search" aria-label="搜索客户档案" onSubmit={event => { event.preventDefault(); search(draft.trim()) }}>
        <label className="search-box"><Icon name="search" size={18} />
          <input aria-label="客户名称或来源客户编号" placeholder="搜索客户名称或来源客户编号" value={draft} maxLength={128} onChange={event => setDraft(event.target.value)} />
        </label>
        <button className="button primary" type="submit">搜索</button>
        {(draft || keyword) && <button className="text-button" type="button" onClick={() => { setDraft(''); search('') }}>清除搜索</button>}
      </form>
      <div className="crm-view-switch" role="group" aria-label="客户档案视图">
        <button type="button" className="button secondary" aria-pressed={view === 'list'} onClick={() => setView('list')}>列表</button>
        <button type="button" className="button secondary" aria-pressed={view === 'department'} onClick={() => setView('department')}>按部门</button>
      </div>
    </div>
    {notice && <p className="panel-note" role="status">{notice}</p>}
    {view === 'list' ? <CustomerResults key={revision} {...results} initialSelected={createdId} /> : <div className="crm-department-groups">
      {departments.map(unit => <DepartmentGroup key={unit.id} name={unit.name}>
        <CustomerResults key={revision} {...results} departmentId={unit.id} />
      </DepartmentGroup>)}
      <DepartmentGroup name="未分配部门"><CustomerResults key={revision} {...results} departmentId={unassignedCrmDepartment} /></DepartmentGroup>
    </div>}
    {adding && <CrmCustomerDialog departments={departments} people={people} onClose={() => setAdding(false)} onCreated={id => {
      setAdding(false)
      setNotice('客户已创建。')
      setDraft('')
      setKeyword('')
      setView('list')
      setCreatedId(id)
      setRevision(value => value + 1)
    }} />}
  </section>
}
