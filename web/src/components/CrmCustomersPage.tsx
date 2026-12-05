import { Fragment, useEffect, useMemo, useState } from 'react'
import { emptyCustomerFilters, readCrmCustomers, readCrmDetails } from '../api/crmCustomers.ts'
import type { CustomerFilters } from '../api/crmCustomers.ts'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerSources, customerTypes } from '../data/customerImport.ts'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmCustomerDialog } from './CrmCustomerDialog.tsx'
import { CustomerAllocationDialog } from './CustomerAllocationDialog.tsx'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'
import './customerImport.css'
import { mallHeaders } from '../data/mallCustomerImport.ts'

function CustomerProfileDetails({ id, name, customerType, source, people, onChanged }: {
  id: string; name: string; customerType: keyof typeof customerTypes; source: keyof typeof customerSources;
  people: Person[]; onChanged: (notice: string) => void
}) {
  const [profile, setProfile] = useState<Awaited<ReturnType<typeof readCrmDetails>> | null>(null)
  const [allocating, setAllocating] = useState(false)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    void readCrmDetails(apiClient, id, controller.signal).then(value => {
      if (!controller.signal.aborted) { setProfile(value); setError('') }
    }).catch(reason => { if (!controller.signal.aborted) setError(errorMessage(reason)) })
    return () => controller.abort()
  }, [id, reload])
  if (!profile) return error ? <p role="alert">{error}</p> : <p role="status">正在加载客户详情…</p>
  const member = profile.mallRecords[0] ?? {}
  const orders = profile.mallRecords.filter(record => ['订单编号','交易单号','商品信息','订单金额','实付金额','订单状态','下单时间','支付状态','快递单号'].some(key=>record[key]))
  const values = [
    ['用户名称', name], ['客户类型', customerTypes[customerType]], ['来源', customerSources[source]],
    ['会员编号', profile.details.membershipNumber], ['会员等级', profile.details.membershipTier], ['邮箱', profile.details.email],
    ['手机号', member['手机号'] || profile.details.phone],
    ['会员到期日', member['会员到期日'] || profile.details.membershipExpiresOn],
    ...['会员备注','会员权益已省金额','活动参与次数','未中奖次数'].map(key => [key, member[key]]),
  ]
  return <section className="customer-profile-content" aria-label={`${name}的资料`}>
    <div className="customer-detail-heading"><h3>会员信息</h3><button className="button primary" type="button" onClick={() => setAllocating(true)}>{profile.ownerUserId ? '调整服务分配' : '分配客户'}</button></div>
    <dl className="detail-grid">{values.map(([label,value]) => <div key={label}><dt>{label}</dt><dd>{value || '—'}</dd></div>)}</dl>
    <div className="customer-service-status"><strong>服务分配</strong><span>{profile.ownerName || '未分配'}</span>
      {profile.serviceInstruction && <p>{profile.serviceInstruction}</p>}
    </div>
    <h3>订单记录 · {orders.length} 条</h3>
    {orders.length ? orders.map((record,index) => <details className="customer-order" key={index}>
      <summary><span>{record['订单编号'] || `订单 ${index+1}`}</span><span>{record['商品信息'] || '商品未填写'}</span><span>{record['订单状态'] || '—'}</span><span>{record['实付金额'] ? `实付 ¥${record['实付金额']}` : '—'}</span></summary>
      <dl className="detail-grid">{mallHeaders.filter(header => header === '序号' || mallHeaders.indexOf(header) >= 7).map(header => <div key={header}><dt>{header}</dt><dd>{record[header] || '—'}</dd></div>)}</dl>
    </details>) : <p>暂无商城订单记录。</p>}
    {allocating && <CustomerAllocationDialog id={id} name={name} people={people} profile={profile} onClose={() => setAllocating(false)} onSaved={message => {
      setAllocating(false); setReload(value => value+1); onChanged(message)
    }} />}
  </section>
}

type FilterColumn = [keyof CustomerFilters, string, { value: string; label: string }[]]

function CustomerTag({ children, tone }: { children: string; tone: string }) {
  return <span className={`badge customer-tag customer-tag-${tone}`}>{children}</span>
}

interface ResultsProps {
  keyword: string
  refreshKey: object
  people: Person[]
  onChanged: (notice: string) => void
  initialSelected?: string | null
  filters: CustomerFilters
  columns: FilterColumn[]
  onFilter: (field: keyof CustomerFilters, value: string) => void
  onTiers: (values: string[]) => void
}

function CustomerResults({ keyword, refreshKey, people, onChanged, initialSelected, filters, columns, onFilter, onTiers }: ResultsProps) {
  const [cursors, setCursors] = useState<(string | null)[]>([null])
  const [result, setResult] = useState<{ cursors: typeof cursors; refreshKey: object; page?: Awaited<ReturnType<typeof readCrmCustomers>>; error?: string } | null>(null)
  const [expanded, setExpanded] = useState<Set<string>>(() => new Set(initialSelected ? [initialSelected] : []))
  const current = result?.cursors === cursors && result.refreshKey === refreshKey ? result : null
  const page = current?.page
  useEffect(() => {
    const controller = new AbortController()
    void readCrmCustomers(apiClient, keyword, cursors.at(-1) ?? null, controller.signal, undefined, filters).then(page => {
      if (!controller.signal.aborted) { setResult({ cursors, refreshKey, page }); onTiers(page.membershipTiers ?? []) }
    }).catch(reason => {
      if (!controller.signal.aborted) setResult({ cursors, refreshKey, error: errorMessage(reason) })
    })
    return () => controller.abort()
  }, [cursors, keyword, refreshKey, filters, onTiers])

  function showPage(next: typeof cursors) {
    setExpanded(new Set())
    setCursors(next)
  }

  return <>
    <div className="personnel-table-scroll">
      <table className="personnel-table crm-customer-table">
        <thead><tr><th scope="col">用户名称</th>{columns.map(([field, label, options]) => <th scope="col" key={field} data-filtered={!!filters[field]}>
          <Select className="customer-header-filter" label={`${label}筛选`} value={filters[field]} options={options}
            triggerLabel={filters[field] ? `${label} · ${options.find(option => option.value === filters[field])?.label ?? filters[field]}` : label}
            popupMinWidth={180} onChange={value => onFilter(field, value)} />
        </th>)}</tr></thead>
        <tbody>{!current ? <tr><td colSpan={6}><div className="empty-state" role="status">正在加载客户档案…</div></td></tr>
          : current.error ? <tr><td colSpan={6}><div className="empty-state"><p role="alert">{current.error}</p><button className="button secondary" type="button" onClick={() => showPage([null])}>重新加载第一页</button></div></td></tr>
          : !page?.items.length ? <tr><td colSpan={6}><div className="empty-state" role="status">{keyword || Object.values(filters).some(Boolean) ? '没有找到匹配的客户，请调整筛选条件。' : '暂无客户档案。'}</div></td></tr>
          : page.items.map(item => <Fragment key={item.id}><tr>
          <td><button type="button" className="text-button" aria-expanded={expanded.has(item.id)} onClick={() => setExpanded(previous => { const next = new Set(previous); if (next.has(item.id)) next.delete(item.id); else next.add(item.id); return next })}>{item.name}</button></td>
          <td><CustomerTag tone={item.customerType === 'PERSONAL' ? 'blue' : 'purple'}>{customerTypes[item.customerType]}</CustomerTag></td>
          <td><CustomerTag tone={{ MALL: 'teal', TICKETING: 'purple', OFFLINE: 'amber', OTHER: 'neutral' }[item.source]}>{customerSources[item.source]}</CustomerTag></td>
          <td>{item.membershipTier ? <CustomerTag tone={/金/.test(item.membershipTier) ? 'amber' : /银/.test(item.membershipTier) ? 'slate' : /年/.test(item.membershipTier) ? 'purple' : 'blue'}>{item.membershipTier}</CustomerTag> : '—'}</td>
          <td>{item.membershipExpiresOn || '—'}</td>
          <td><CustomerTag tone={item.ownerName ? 'green' : 'neutral'}>{item.ownerName ? '已分配' : '未分配'}</CustomerTag></td>
        </tr>{expanded.has(item.id) && <tr><td colSpan={6}><CustomerProfileDetails id={item.id} name={item.name} customerType={item.customerType} source={item.source} people={people} onChanged={onChanged} /></td></tr>}</Fragment>)}</tbody>
      </table>
    </div>
    {page && (page.items.length > 0 || cursors.length > 1) && <div className="table-footer">
      <span role="status">本页 {page.items.length} 条</span>
      <div className="crm-customer-pagination" aria-label="客户档案分页">
        <button className="button secondary" type="button" disabled={cursors.length === 1} onClick={() => showPage(cursors.slice(0, -1))}>上一页</button>
        <span>第 {cursors.length} 页</span>
        <button className="button secondary" type="button" disabled={page.nextCursor === null || cursors.includes(page.nextCursor)} onClick={() => showPage([...cursors, page.nextCursor])}>下一页</button>
      </div>
    </div>}
  </>
}

export function CrmCustomersPage({ refreshKey, people }: { refreshKey: object; units: OrgUnit[]; people: Person[] }) {
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [revision, setRevision] = useState(0)
  const [createdId, setCreatedId] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const [notice, setNotice] = useState('')
  const [filters, setFilters] = useState<CustomerFilters>({...emptyCustomerFilters})
  const [tierOptions, setTierOptions] = useState<string[]>([])
  const queryRefresh = useMemo(() => ({ refreshKey, revision }), [refreshKey, revision])
  const columns: FilterColumn[] = [
        ['customerType','客户类型',[{value:'',label:'全部类型'},...Object.entries(customerTypes).map(([value,label])=>({value,label}))]],
        ['source','来源',[{value:'',label:'全部来源'},...Object.entries(customerSources).map(([value,label])=>({value,label}))]],
        ['membershipTier','会员等级',[{value:'',label:'全部等级'},...Array.from(new Set([...tierOptions,...(filters.membershipTier ? [filters.membershipTier] : [])])).map(value=>({value,label:value}))]],
        ['membershipExpiry','会员到期日',[{value:'',label:'全部到期情况'},{value:'ACTIVE',label:'未到期'},{value:'EXPIRING',label:'30 天内到期'},{value:'EXPIRED',label:'已到期'},{value:'NONE',label:'未填写到期日'}]],
        ['assignment','服务分配',[{value:'',label:'全部分配情况'},{value:'ASSIGNED',label:'已分配'},{value:'UNASSIGNED',label:'未分配'}]],
      ]
  function onFilter(field: keyof CustomerFilters, value: string) { setFilters(previous => ({...previous, [field]: value})) }
  const results = { keyword, refreshKey: queryRefresh, people, filters, columns, onFilter, onTiers: setTierOptions, onChanged(message: string) {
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
          <input aria-label="用户名称" placeholder="搜索用户名称" value={draft} maxLength={128} onChange={event => setDraft(event.target.value)} />
        </label>
        <button className="button primary" type="submit">搜索</button>
        {(draft || keyword) && <button className="text-button" type="button" onClick={() => { setDraft(''); search('') }}>清除搜索</button>}
      </form>
      {Object.values(filters).some(Boolean) && <button className="text-button" type="button" onClick={() => setFilters({...emptyCustomerFilters})}>清空筛选</button>}
    </div>
    {notice && <p className="panel-note" role="status">{notice}</p>}
    <CustomerResults key={`${createdId ?? 'customers'}:${keyword}:${JSON.stringify(filters)}`} {...results} initialSelected={createdId} />
    {adding && <CrmCustomerDialog onClose={() => setAdding(false)} onCreated={id => {
      setAdding(false)
      setNotice('客户已创建。')
      setDraft('')
      setKeyword('')
      setFilters({...emptyCustomerFilters})
      setCreatedId(id)
      setRevision(value => value + 1)
    }} />}
  </section>
}
