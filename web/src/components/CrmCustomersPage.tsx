import { useEffect, useMemo, useState } from 'react'
import { emptyCustomerFilters, readCrmCustomers } from '../api/crmCustomers.ts'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { useServiceQuery } from '../api/customerService.ts'
import { CrmSearchField } from './CrmSearchField.tsx'
import { CrmCustomerDialog } from './CrmCustomerDialog.tsx'
import { CustomerDetailPage } from './CustomerDetailPage.tsx'
import { Select } from './Select.tsx'
import './customerImport.css'

const membershipOptions = [
  { value: '', label: '全部会员状态' }, { value: 'ACTIVE', label: '有效会员' },
  { value: 'EXPIRED', label: '已到期' }, { value: 'NONE', label: '无到期日' },
]

function CustomerResults({ keyword, membership, refresh, onSelect }: {
  keyword: string; membership: string; refresh: object; onSelect: (id: string, name: string) => void
}) {
  const [cursors, setCursors] = useState<(string | null)[]>([null])
  const [result, setResult] = useState<{ cursors: typeof cursors; refresh: object; page?: Awaited<ReturnType<typeof readCrmCustomers>>; error?: string }>()
  const current = result?.cursors === cursors && result.refresh === refresh ? result : undefined
  const page = current?.page

  useEffect(() => {
    const controller = new AbortController()
    const filters = { ...emptyCustomerFilters, customerType: 'PERSONAL', membershipExpiry: membership }
    void readCrmCustomers(apiClient, keyword, cursors.at(-1) ?? null, controller.signal, undefined, filters)
      .then(page => { if (!controller.signal.aborted) setResult({ cursors, refresh, page }) })
      .catch(error => { if (!controller.signal.aborted) setResult({ cursors, refresh, error: errorMessage(error) }) })
    return () => controller.abort()
  }, [cursors, keyword, membership, refresh])

  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai', dateStyle: 'short' }).format(new Date())
  return <>
    <div className="personnel-table-scroll">
      <table className="personnel-table crm-customer-table mall-customer-table">
        <thead><tr>{['姓名', '客户 ID', '会员状态', '会员到期日'].map(column => <th key={column} scope="col">{column}</th>)}</tr></thead>
        <tbody>{page?.items.map(item => {
          const expired = !!item.membershipExpiresOn && item.membershipExpiresOn < today
          const label = expired ? '已到期' : item.isMember ? '有效会员' : '非会员'
          return <tr className="mall-customer-row" key={item.id} onClick={() => onSelect(item.id, item.name)}>
            <td><button type="button" className="text-button" onClick={event => { event.stopPropagation(); onSelect(item.id, item.name) }}>{item.name}</button></td>
            <td>{item.mallUserId || '未绑定'}</td>
            <td><span className={`badge customer-tag customer-tag-${expired ? 'amber' : item.isMember ? 'green' : 'neutral'}`}>{label}</span></td>
            <td>{item.membershipExpiresOn || '—'}</td>
          </tr>
        })}</tbody>
      </table>
      {!current ? <div className="empty-state" role="status">正在加载客户档案…</div> :
        current.error ? <p className="service-state" role="alert">{current.error}</p> :
        page?.items.length === 0 && <div className="empty-state" role="status">没有匹配的个人客户。</div>}
    </div>
    {page && <div className="table-footer">
      <span role="status">共 {page.totalCount ?? page.items.length} 位客户</span>
      <div className="crm-customer-pagination" aria-label="客户档案分页">
        <button className="button secondary" type="button" disabled={cursors.length === 1} onClick={() => setCursors(old => old.slice(0, -1))}>上一页</button>
        <span>{cursors.length}/{page.totalPages ?? '—'}</span>
        <button className="button secondary" type="button" disabled={page.nextCursor === null || cursors.includes(page.nextCursor)}
          onClick={() => setCursors(old => [...old, page.nextCursor])}>下一页</button>
      </div>
    </div>}
  </>
}

export function CrmCustomersPage({ refreshKey }: { refreshKey: object }) {
  const capabilities = useServiceQuery<{ canAssignCustomer: boolean }>('/crm/customer-capabilities', refreshKey)
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [membership, setMembership] = useState('')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState<{ id: string; name: string }>()
  const [adding, setAdding] = useState(false)
  const refresh = useMemo(() => ({ refreshKey, revision }), [refreshKey, revision])
  return <section className="panel" aria-labelledby="crm-customers-title">
    <div className="panel-heading"><h2 id="crm-customers-title">客户列表</h2>
      {capabilities.data?.canAssignCustomer && <button className="button primary" type="button" onClick={() => setAdding(true)}>新增客户</button>}
    </div>
    <div className="crm-directory-toolbar">
      <CrmSearchField value={draft} query={keyword} onChange={setDraft} onSearch={setKeyword}
        label="搜索客户" placeholder="搜索客户姓名或 ID" />
      <Select label="会员状态筛选" options={membershipOptions} value={membership} onChange={setMembership} />
    </div>
    <CustomerResults key={`${keyword}: ${membership}`} keyword={keyword} membership={membership} refresh={refresh}
      onSelect={(id, name) => setSelected({ id, name })} />
    {selected && <CustomerDetailPage key={selected.id} id={selected.id} name={selected.name} onClose={() => setSelected(undefined)}
      onChanged={() => setRevision(value => value + 1)} />}
    {adding && <CrmCustomerDialog personalOnly onClose={() => setAdding(false)} onCreated={id => {
      setAdding(false)
      setRevision(value => value + 1)
      setSelected({ id, name: '客户详情' })
    }} />}
  </section>
}
