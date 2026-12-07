import { useEffect, useMemo, useState } from 'react'
import { emptyCustomerFilters, readCrmCustomers } from '../api/crmCustomers.ts'
import type { CustomerFilters } from '../api/crmCustomers.ts'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerSources, customerTypes } from '../data/customerImport.ts'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmCustomerDialog } from './CrmCustomerDialog.tsx'
import { CustomerWorkspace } from './CustomerWorkspace.tsx'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'
import './customerImport.css'

type FilterColumn = [keyof CustomerFilters, string, { value: string; label: string }[]]

function CustomerTag({ children, tone }: { children: string; tone: string }) {
  return <span className={`badge customer-tag customer-tag-${tone}`}>{children}</span>
}

interface ResultsProps {
  onViewed?: (customer:{id:string;name:string})=>void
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

function CustomerResults({ keyword, refreshKey, onChanged, initialSelected, filters, columns, onFilter, onTiers, onViewed }: ResultsProps) {
  const [cursors, setCursors] = useState<(string | null)[]>([null])
  const [result, setResult] = useState<{ cursors: typeof cursors; refreshKey: object; page?: Awaited<ReturnType<typeof readCrmCustomers>>; error?: string } | null>(null)
  const [opened,setOpened] = useState<{id:string;name:string}[]>(initialSelected ? [{id:initialSelected,name:'新建客户'}] : [])
  const [selected,setSelected] = useState<string|null>(initialSelected ?? null)
  function open(id:string,name:string){setOpened(previous=>previous.some(c=>c.id===id)?previous:[...previous,{id,name}]);setSelected(id);onViewed?.({id,name})}
  function select(id:string){setSelected(id);const customer=opened.find(c=>c.id===id);if(customer)onViewed?.(customer)}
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
    setCursors(next)
  }

  return <>
    {opened.length>0 && <nav className="service-open-customers" aria-label="已打开客户">{opened.map(c=><button className="text-button" key={c.id} onClick={()=>select(c.id)}>{c.name}</button>)}</nav>}
    <div className="personnel-table-scroll">
      <table className="personnel-table crm-customer-table">
        <thead><tr><th scope="col">客户名称</th>{columns.map(([field, label, options]) => <th scope="col" key={field} data-filtered={!!filters[field]}>
          <Select className="customer-header-filter" label={`${label}筛选`} value={filters[field]} options={options}
            triggerLabel={filters[field] ? `${label} · ${options.find(option => option.value === filters[field])?.label ?? filters[field]}` : label}
            popupMinWidth={180} onChange={value => onFilter(field, value)} />
        </th>)}<th scope="col">操作</th></tr></thead>
        <tbody>{!current ? <tr><td colSpan={7}><div className="empty-state" role="status">正在加载客户档案…</div></td></tr>
          : current.error ? <tr><td colSpan={7}><div className="empty-state"><p role="alert">{current.error}</p><button className="button secondary" type="button" onClick={() => showPage([null])}>重新加载第一页</button></div></td></tr>
          : !page?.items.length ? <tr><td colSpan={7}><div className="empty-state" role="status">{keyword || Object.values(filters).some(Boolean) ? '没有找到匹配的客户，请调整筛选条件。' : '暂无客户档案。'}</div></td></tr>
          : page.items.map(item => <tr key={item.id}>
          <td><button type="button" className="text-button" onClick={() => open(item.id,item.name)}>{item.name}</button></td>
          <td><CustomerTag tone={item.customerType === 'PERSONAL' ? 'blue' : 'purple'}>{customerTypes[item.customerType]}</CustomerTag></td>
          <td><CustomerTag tone={{ MALL: 'teal', TICKETING: 'purple', OFFLINE: 'amber', OTHER: 'neutral' }[item.source]}>{customerSources[item.source]}</CustomerTag></td>
          <td>{item.membershipTier ? <CustomerTag tone={/金/.test(item.membershipTier) ? 'amber' : /银/.test(item.membershipTier) ? 'slate' : /年/.test(item.membershipTier) ? 'purple' : 'blue'}>{item.membershipTier}</CustomerTag> : '—'}</td>
          <td>{item.membershipExpiresOn || '—'}</td>
          <td><CustomerTag tone={item.ownerName ? 'green' : 'neutral'}>{item.ownerName ? '已分配' : '未分配'}</CustomerTag></td>
          <td><button type="button" className="text-button" onClick={()=>open(item.id,item.name)} aria-label={`查看${item.name}详情`}>查看详情</button></td>
        </tr>)}</tbody>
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
    {selected && <CustomerWorkspace key={selected} id={selected} name={opened.find(c=>c.id===selected)?.name || '客户详情'} openCustomers={opened} onViewed={onViewed} onSelect={select} onClose={()=>setSelected(null)} onChanged={()=>onChanged('客户服务信息已更新。')} />}
  </>
}

export function CrmCustomersPage({ refreshKey, people, onViewed }: { refreshKey: object; units: OrgUnit[]; people: Person[]; onViewed?:(customer:{id:string;name:string})=>void }) {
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
  const results = { onViewed, keyword, refreshKey: queryRefresh, people, filters, columns, onFilter, onTiers: setTierOptions, onChanged(message: string) {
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
      <h2 id="crm-customers-title">客户管理</h2>
      <div className="customer-import-actions">
        <a className="button secondary" href="#customer-import">批量导入</a>
        <button className="button primary" type="button" onClick={() => { setNotice(''); setAdding(true) }}>新增客户</button>
      </div>
    </div>
    <div className="crm-directory-toolbar">
      <form className="filters" role="search" aria-label="搜索客户档案" onSubmit={event => { event.preventDefault(); search(draft.trim()) }}>
        <label className="search-box"><Icon name="search" size={18} />
          <input aria-label="用户名称" placeholder="搜索客户名称" value={draft} maxLength={128} onChange={event => setDraft(event.target.value)} />
        </label>
        <button className="button primary" type="submit">搜索</button>
        {(draft || keyword) && <button className="text-button" type="button" onClick={() => { setDraft(''); search('') }}>清除搜索</button>}
      </form>
      <div className="crm-customer-quick-views" aria-label="客户范围">{[{value:'',label:'全部客户'},{value:'UNASSIGNED',label:'未分配客户'},{value:'ASSIGNED',label:'已分配客户'}].map(item=><button type="button" key={item.value} aria-pressed={filters.assignment===item.value} onClick={()=>onFilter('assignment',item.value)}>{item.label}</button>)}</div>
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
