import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { useServiceQuery } from '../api/customerService.ts'
import type { ServicePage } from '../api/customerService.ts'
import { CrmDialog } from './crm/shared.tsx'
import { CrmSearchField } from './CrmSearchField.tsx'
import { Select } from './Select.tsx'
import { DateField } from './DateTimeField.tsx'
import './crmRelationshipDesk.css'

type Customer = { id: string; name: string; isMember?: boolean; membershipExpiresOn?: string | null }
type Activity = { id: string; title: string; eventDate: string; location: string; note?: string | null; guests: Customer[] }
type Award = { id: string; title: string; customerName: string; awardMonth: string; kind: 'GIFT' | 'DRAW'; valueAmount: number; note?: string | null }
type Mode = 'activities' | 'awards'
const currency = new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' })
const awardTypes = { GIFT: '赠礼', DRAW: '中奖' }

export function CrmRelationshipDesk({ mode, active, revision, customer }: {
  mode: Mode; active: boolean; revision: number; customer?: Customer
}) {
  const activities = mode === 'activities'
  const title = activities ? '内部活动' : '赠礼与中奖'
  const endpoint = activities ? '/admin/crm/internal-events' : '/admin/crm/member-awards'
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [month, setMonth] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [kind, setKind] = useState('')
  const [pages, setPages] = useState<(string | null)[]>([null])
  const [refresh, setRefresh] = useState(0)
  const [adding, setAdding] = useState(false)
  const [selected, setSelected] = useState<Activity | Award | null>(null)
  const [notice, setNotice] = useState('')
  const query = new URLSearchParams({ keyword, limit: '20' })
  const cursor = pages.at(-1)
  if (cursor) query.set('cursor', cursor)
  if (from) query.set('from', from)
  if (to) query.set('to', to)
  if (month) query.set('month', month)
  if (kind) query.set('kind', kind)
  if (customer) query.set('customerId', customer.id)
  const result = useServiceQuery<ServicePage<Activity | Award> & { canCreate: boolean }>(
    active ? endpoint + '?' + query : null, revision + ':' + refresh,
  )
  const rows = result.data?.items
  function reset() { setPages([null]); setSelected(null) }

  return <section className={customer ? 'crm-relation-desk' : 'panel crm-record-desk crm-relation-desk'}>
    <header className="panel-heading crm-desk-heading">
      <div><h2>{title}</h2><p>{activities ? '安排内部会面、观演和参访，按活动查看受邀客户。' : '登记每次赠礼或中奖，按客户和月份查看发放记录。'}</p></div>
      {result.data?.canCreate && <button type="button" className="button primary" onClick={() => { setAdding(true); setNotice('') }}>{activities ? '新建活动' : '登记权益'}</button>}
    </header>
    <div className="crm-record-tools crm-desk-filters">
      <CrmSearchField value={draft} query={keyword} onChange={setDraft} onSearch={value => { setKeyword(value); reset() }} label={activities ? '搜索活动' : '搜索权益记录'} placeholder={activities ? '搜索活动、地点或受邀客户' : '搜索客户或礼品名称'} />
      {activities ? <>
        <label className="crm-record-date">起始日期<DateField label="起始日期" value={from} onChange={value => { setFrom(value); reset() }} /></label>
        <label className="crm-record-date">截止日期<DateField label="截止日期" value={to} onChange={value => { setTo(value); reset() }} /></label>
      </> : <>
        <label className="crm-month-filter">权益月份<input type="month" value={month} onChange={event => { setMonth(event.target.value); reset() }} /></label>
        <Select label="权益类型" value={kind} onChange={value => { setKind(value); reset() }} options={[{ value: '', label: '全部权益类型' }, { value: 'GIFT', label: '赠礼' }, { value: 'DRAW', label: '中奖' }]} />
      </>}
      {(keyword || month || kind || from || to) && <button type="button" className="text-button" onClick={() => { setDraft(''); setKeyword(''); setMonth(''); setKind(''); setFrom(''); setTo(''); reset() }}>清空筛选</button>}
    </div>
    {notice && <p className="panel-note" role="status">{notice}</p>}
    {!rows?.length ? <p className="crm-record-empty" role={result.error ? 'alert' : 'status'}>{result.error || (rows ? '暂无符合条件的记录' : '正在加载记录…')}</p> :
      <div className="personnel-table-scroll crm-desk-table"><table className="personnel-table" aria-label={title}>
        <thead><tr>{(activities ? ['活动名称', '举办日期', '地点', '受邀客户', '操作'] : ['礼品或奖品', '客户', '权益月份', '类型', '单次价值', '操作']).map(label => <th key={label} scope="col">{label}</th>)}</tr></thead>
        <tbody>{rows.map(row => <tr key={row.id}><td><strong>{row.title}</strong></td>
          {'eventDate' in row ? <><td>{row.eventDate}</td><td>{row.location}</td><td>{row.guests.length} 位</td></> :
            <><td>{row.customerName}</td><td>{row.awardMonth.slice(0, 7)}</td><td>{awardTypes[row.kind]}</td><td className="crm-amount">{currency.format(row.valueAmount)}</td></>}
          <td><button type="button" className="text-button" onClick={() => setSelected(row)}>查看详情</button></td></tr>)}</tbody>
      </table></div>}
    {rows && <footer className="table-footer"><span>本页 {rows.length} 条</span><div className="crm-customer-pagination">
      <button type="button" className="button secondary" disabled={pages.length === 1} onClick={() => setPages(value => value.slice(0, -1))}>上一页</button><span>第 {pages.length} 页</span>
      <button type="button" className="button secondary" disabled={!result.data?.nextCursor} onClick={() => setPages(value => [...value, result.data!.nextCursor])}>下一页</button>
    </div></footer>}
    {active && adding && <RelationshipEditor mode={mode} endpoint={endpoint} customer={customer} onClose={() => setAdding(false)}
      onSaved={() => { setAdding(false); setDraft(''); setKeyword(''); setMonth(''); setKind(''); setFrom(''); setTo(''); reset(); setRefresh(value => value + 1); setNotice(activities ? '活动已保存' : '权益已登记') }}/>}
    {active && selected && <CrmDialog wide title={selected.title} onClose={() => setSelected(null)}>
      <dl className="service-facts">{'eventDate' in selected ? <>
        <div><dt>举办日期</dt><dd>{selected.eventDate}</dd></div><div><dt>地点</dt><dd>{selected.location}</dd></div>
        <div><dt>受邀客户</dt><dd><ul className="crm-guest-list">{selected.guests.map(guest => <li key={guest.id}>{guest.name}</li>)}</ul></dd></div>
      </> : <>
        <div><dt>客户</dt><dd>{selected.customerName}</dd></div><div><dt>权益月份</dt><dd>{selected.awardMonth.slice(0, 7)}</dd></div>
        <div><dt>类型</dt><dd>{awardTypes[selected.kind]}</dd></div><div><dt>单次价值</dt><dd>{currency.format(selected.valueAmount)}</dd></div>
      </>}{selected.note && <div className="crm-note"><dt>备注</dt><dd>{selected.note}</dd></div>}</dl>
    </CrmDialog>}
  </section>
}

function RelationshipEditor({ mode, endpoint, customer, onClose, onSaved }: {
  mode: Mode; endpoint: string; customer?: Customer; onClose: () => void; onSaved: () => void
}) {
  const activities = mode === 'activities'
  const [picked, setPicked] = useState<Customer[]>(customer ? [customer] : [])
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [cursor, setCursor] = useState<string | null>(null)
  const [back, setBack] = useState<(string | null)[]>([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const query = new URLSearchParams({ keyword, limit: '10' })
  if (cursor) query.set('cursor', cursor)
  const choices = useServiceQuery<ServicePage<Customer>>(customer ? null : '/crm/customers?' + query)
  const label = activities ? '受邀客户' : '获赠或中奖客户'
  const name = activities ? '活动名称' : '礼品或奖品'

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    if (!picked.length) { setError('请先选择客户'); return }
    const form = new FormData(event.currentTarget)
    const field = (key: string) => String(form.get(key) ?? '').trim()
    const title = field('title')
    const note = field('note')
    if (!title || (activities && !field('location'))) { setError('请补齐活动或礼品资料'); return }
    const body = activities
      ? { title, note, eventDate: field('date'), location: field('location'), customerIds: picked.map(item => item.id) }
      : { title, note, month: field('date'), kind: field('kind'), valueAmount: Number(field('value')), customerId: picked[0].id }
    pending.current = true
    setBusy(true)
    setError('')
    try { await apiClient.request(endpoint, { method: 'POST', body }); onSaved() }
    catch (cause) { setError(errorMessage(cause)) }
    finally { pending.current = false; setBusy(false) }
  }

  return <CrmDialog title={activities ? '新建内部活动' : '登记会员权益'} onClose={onClose} busy={busy} wide>
    <form id="crm-relationship-form" onSubmit={event => void save(event)}>
      <fieldset disabled={busy} className="crm-fields crm-relation-fields">
        <label>{name}<input name="title" required maxLength={160} /></label>
        <label>{activities ? '举办日期' : '权益月份'}<input name="date" type={activities ? 'date' : 'month'} required /></label>
        {activities ? <label>地点<input name="location" required maxLength={160} /></label> : <>
          <label>类型<select name="kind"><option value="GIFT">赠礼</option><option value="DRAW">中奖</option></select></label>
          <label>单次价值（元）<input name="value" type="number" required min="0" max="9999999999.99" step="0.01" /></label>
        </>}
        <label className="crm-relation-wide">备注<textarea name="note" maxLength={2000} rows={2} /></label>
      </fieldset>
    </form>
    <section className="crm-relation-picker" aria-label={label}>
      <header><h3>{label}</h3><span>已选 {picked.length} 位</span></header>
      <ul className="crm-guest-list">{picked.map(item => <li key={item.id}>{item.name}{!customer && <button type="button" disabled={busy} className="text-button" aria-label={'移除 ' + item.name} onClick={() => setPicked(value => value.filter(person => person.id !== item.id))}>移除</button>}</li>)}</ul>
      {!customer && <fieldset disabled={busy} className="crm-picker-controls">
        <CrmSearchField value={draft} query={keyword} onChange={setDraft} onSearch={value => { setKeyword(value); setCursor(null); setBack([]) }} label="查找客户" placeholder="输入客户名称" />
        {choices.data ? <ul className="crm-picker-options">{choices.data.items.map(item => {
          const chosen = picked.some(person => person.id === item.id)
          return <li key={item.id}><button type="button" className="button secondary" aria-pressed={chosen} disabled={!chosen && activities && picked.length >= 100}
            onClick={() => setPicked(value => chosen ? value.filter(person => person.id !== item.id) : activities ? [...value, item] : [item])}>{item.name}</button></li>
        })}{!choices.data.items.length && <li>没有匹配客户</li>}</ul> : <p role={choices.error ? 'alert' : 'status'}>{choices.error || '正在加载客户…'}</p>}
        <div className="crm-customer-pagination"><button type="button" className="button secondary" disabled={!back.length}
          onClick={() => { setCursor(back.at(-1) ?? null); setBack(items => items.slice(0, -1)) }}>上一组</button>
          <button type="button" className="button secondary" disabled={!choices.data?.nextCursor}
            onClick={() => { setBack(items => [...items, cursor]); setCursor(choices.data!.nextCursor) }}>下一组</button></div>
      </fieldset>}
    </section>
    {error && <p className="error-message" role="alert">{error}</p>}
    <div className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>取消</button><button type="submit" form="crm-relationship-form" className="button primary" disabled={busy}>{busy ? '正在保存…' : '保存'}</button></div>
  </CrmDialog>
}
