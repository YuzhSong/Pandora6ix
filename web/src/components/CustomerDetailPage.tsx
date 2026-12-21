import { useId, useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { apiClient } from '../api/config.ts'
import { serviceMethods, servicePath, serviceTime, useServiceQuery } from '../api/customerService.ts'
import type { ServiceProfile, ServiceRecord, TimelineRecord } from '../api/customerService.ts'
import { errorMessage } from '../api/feedback.ts'
import { mallCustomerPath } from '../api/mallOrders.ts'
import type { MallMembership, MallPeriod } from '../api/mallOrders.ts'
import { CustomerManualOrder } from './CustomerManualOrder.tsx'
import { CrmSearchField } from './CrmSearchField.tsx'
import { CustomerMallOrders, CustomerRecordDetail, CursorControls, MallRecordDialog, OrderFacts } from './MallOrderViews.tsx'
import { displayAmount } from '../data/mallMoney.ts'
import { useMallCursorPage } from './useMallCursorPage.ts'
import { Icon } from './Icon.tsx'
import './customerWorkspace.css'
import './mallCrm.css'

const sections = [
  { label: '客户资料', icon: 'people' }, { label: '客户时间轴', icon: 'chart' },
  { label: '跟进记录', icon: 'journal' }, { label: '订单记录', icon: 'layers' },
] as const

function State({ error, children }: { error?: string; children: ReactNode }) {
  return <p className="service-state" role={error ? 'alert' : 'status'}>{error || children}</p>
}

function PeriodSummary({ period }: { period: MallPeriod }) {
  return <div className="mall-period">
    <dl className="service-facts mall-period-facts">
      <div><dt>会员资格</dt><dd><span className={`badge customer-tag customer-tag-${period.active ? 'green' : 'neutral'}`}>{period.active ? '有效会员' : '已到期'}</span></dd></div>
      <div><dt>会员周期</dt><dd><span className="mall-date">{period.startsOn}</span> 至 <span className="mall-date">{period.endsOn}</span></dd></div>
      <div><dt>会员期间累计消费</dt><dd className="mall-spending">{displayAmount(period.spending)}</dd></div>
      <div><dt>会员期间累计已省</dt><dd className="mall-spending">{displayAmount(period.savings)}</dd>
        {period.missingSavingsCount > 0 && <small className="mall-secondary">{period.missingSavingsCount} 笔未登记，未计入</small>}
      </div>
    </dl>
  </div>
}

function CustomerProfileSection({ profile, membership, error, onChanged }: {
  profile: ServiceProfile; membership?: MallMembership; error?: string; onChanged: () => void
}) {
  const [selectedPeriod, setSelectedPeriod] = useState('')
  const [form, setForm] = useState(false)
  const [formError, setFormError] = useState('')
  const [busy, setBusy] = useState(false)
  const periods = membership?.periods ?? []
  const period = periods.find(value => value.id === selectedPeriod) ?? periods.find(value => value.active) ?? periods[0]

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!form || busy) return
    const value = String(new FormData(event.currentTarget).get('value') || '').trim()
    setBusy(true)
    setFormError('')
    try {
      await apiClient.request(mallCustomerPath(profile.id), { method: 'POST', body: { startsOn: value } })
      setForm(false)
      setSelectedPeriod('')
      onChanged()
    } catch (cause) { setFormError(errorMessage(cause)) }
    finally { setBusy(false) }
  }

  function toggle() {
    setFormError('')
    setForm(value => !value)
  }

  return <>
    <dl className="service-facts mall-profile-facts">
      <div><dt>姓名</dt><dd>{profile.name}</dd></div>
      <div><dt>客户 ID</dt><dd>{membership?.mallUserId ?? '—'}</dd></div>
      <div><dt>联系电话</dt><dd>{String(profile.details.phone || '—')}</dd></div>
      <div><dt>电子邮箱</dt><dd>{String(profile.details.email || '—')}</dd></div>
    </dl>
    {error && <p className="error-message" role="alert">{error}</p>}
    {membership && <>
      {period && <PeriodSummary period={period} />}
      {!period && <p className="mall-secondary">暂无会员周期。已有到期日 {String(profile.details.membershipExpiresOn || '—')} 供核对。</p>}
      <div className="mall-profile-actions">
        {periods.length > 1 && <label className="mall-period-selector">查看会员周期
          <select value={period?.id ?? ''} onChange={event => setSelectedPeriod(event.target.value)}>
            {periods.map(item => <option key={item.id} value={item.id}>{item.startsOn} 至 {item.endsOn}</option>)}
          </select>
        </label>}
        <button type="button" className="button secondary" disabled={busy} onClick={() => toggle()}>登记会员周期</button>
      </div>
    </>}
    {form && <form className="mall-membership-form" onSubmit={event => void save(event)}>
      <label>已确认缴费的会员生效日
        <input name="value" required disabled={busy} type="date" />
      </label>
      <button className="button primary" type="submit" disabled={busy}>确认登记</button>
      <button className="button secondary" type="button" disabled={busy} onClick={() => toggle()}>取消</button>
      {formError && <p className="error-message" role="alert">{formError}</p>}
    </form>}
  </>
}

function CustomerTimeline({ id, revision, onOpen }: { id: string; revision: number; onOpen: (type: string, recordId: string) => void }) {
  const page = useMallCursorPage<TimelineRecord>(servicePath(id, '/timeline?type=ORDER_FOLLOWUP&limit=10'), revision)
  if (page.error || !page.data) return <State error={page.error}>正在加载客户时间轴…</State>
  if (!page.data.items.length) return <State>暂无订单或跟进记录。</State>
  return <>
    <ol className="service-timeline mall-timeline">
      {page.data.items.map(event => <li key={event.id}>
        <time>{serviceTime(event.occurredAt)}</time>
        <span className={`badge customer-tag customer-tag-${event.type === 'ORDER' ? 'teal' : 'blue'}`}>{event.type === 'ORDER' ? '商城订单' : '客户跟进'}</span>
        <button className="text-button mall-timeline-title" type="button" onClick={() => onOpen(event.type, event.recordId)}>{event.title}</button>
        {event.note && <small className="mall-secondary">{event.note}</small>}
      </li>)}
    </ol>
    <div className="mall-pagination"><CursorControls {...page} /></div>
  </>
}

function CustomerFollowups({ id, onOpen }: { id: string; onOpen: (recordId: string) => void }) {
  const [draft, setDraft] = useState('')
  const [query, setQuery] = useState('')
  const options = new URLSearchParams({ limit: '10', keyword: query })
  const page = useMallCursorPage<ServiceRecord>(servicePath(id, `/followups?${options}`))
  return <>
    <CrmSearchField value={draft} query={query} onChange={setDraft} onSearch={setQuery}
      label="筛选跟进记录" placeholder="搜索跟进内容或方式" />
    {page.error || !page.data ? <State error={page.error}>正在加载跟进记录…</State>
      : !page.data.items.length ? <State>{query ? '没有符合条件的跟进记录。' : '暂无跟进记录。'}</State>
      : <><div className="mall-table-scroll"><table className="personnel-table mall-followups-table">
        <thead><tr>{['发生时间', '地点', '跟进内容', '填写人', '查看详情'].map(heading => <th scope="col" key={heading}>{heading}</th>)}</tr></thead>
        <tbody>{page.data.items.map(record => <tr key={record.id}>
          <td>{serviceTime(record.occurredAt)}</td><td>{record.location || '—'}</td>
          <td><span className="mall-followup-snippet">{record.content || '—'}</span>
            {record.method && <small className="mall-secondary">{serviceMethods[record.method] || record.method}</small>}</td>
          <td>{record.recorderName || record.executorName || '—'}</td>
          <td><button type="button" className="text-button" aria-label={`查看详情：${record.content || '跟进记录'}`} onClick={() => onOpen(record.id)}>查看详情</button></td>
        </tr>)}</tbody>
      </table></div><div className="mall-pagination"><CursorControls {...page} /></div></>}
  </>
}

export function CustomerDetailPage({ id, name, initialOrderId, onClose, onChanged }: {
  id: string; name: string; initialOrderId?: string; onClose: () => void; onChanged?: () => void
}) {
  const unique = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const [open, setOpen] = useState([true, true, true, true])
  const [revision, setRevision] = useState(0)
  const [orderRevision, setOrderRevision] = useState(0)
  const [selected, setSelected] = useState<{ type: string; id: string } | null>(
    initialOrderId ? { type: 'ORDER', id: `mall-${initialOrderId}` } : null,
  )
  const [order, setOrder] = useState<Record<string, string>>()
  const customer = useServiceQuery<ServiceProfile>(servicePath(id), revision)
  const membership = useServiceQuery<MallMembership>(mallCustomerPath(id), revision + orderRevision)

  useLayoutEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  function toggle(index: number) {
    setOpen(flags => flags.map((value, item) => item === index ? !value : value))
  }

  function jump(index: number) {
    setOpen(flags => flags.map((value, item) => item === index || value))
    document.getElementById(`${unique}-section-${index}`)?.scrollIntoView({ block: 'start' })
  }

  const openRecord = (type: string, id: string) => setSelected({ type, id })
  const profile = customer.data
  const legacy = profile?.details.mallRecords
  const mallUserId = membership.data?.mallUserId ?? profile?.mallUserId
  function refresh() { setRevision(value => value + 1); onChanged?.() }
  function refreshOrders() { setOrderRevision(value => value + 1); onChanged?.() }
  const panels = profile ? [
    <CustomerProfileSection key="profile" profile={profile} membership={membership.data} error={membership.error}
      onChanged={refresh} />,
    <CustomerTimeline key="timeline" id={id} revision={orderRevision} onOpen={openRecord} />,
    <CustomerFollowups key="followups" id={id} onOpen={recordId => openRecord('FOLLOWUP', recordId)} />,
    <div key="orders">
      {mallUserId && !membership.error && <CustomerManualOrder mallUserId={mallUserId} onImported={refreshOrders} />}
      <CustomerMallOrders id={id} revision={orderRevision} legacy={Array.isArray(legacy) ? legacy : []} onSelect={setOrder} />
    </div>,
  ] : []

  return <dialog className="service-workspace service-workspace-dialog mall-customer-detail" ref={dialog} aria-labelledby={`${unique}-title`}
    onCancel={event => { event.preventDefault(); onClose() }}>
    <header className="service-workspace-head">
      <div><span className="service-eyebrow">客户详情</span><h2 id={`${unique}-title`}>{profile?.name || name}</h2></div>
      <button className="button secondary" type="button" onClick={onClose}><Icon name="close" size={16} />返回列表</button>
    </header>
    {!profile ? <State error={customer.error}>正在加载客户档案…</State> : <div className="mall-customer-scroll">
      <nav className="mall-section-nav" aria-label="客户详情区块">
        {sections.map((section, index) => <div key={section.label}>
          <button type="button" className="text-button" onClick={() => jump(index)}>{section.label}</button>
          <button type="button" className="icon-button mall-disclosure" aria-label={`${open[index] ? '折叠' : '展开'}${section.label}`}
            aria-expanded={open[index]} aria-controls={`${unique}-body-${index}`} onClick={() => toggle(index)}>
            <Icon name="chevron" size={14} />
          </button>
        </div>)}
      </nav>
      <div className="mall-detail-sections">
        {sections.map((section, index) => <section key={section.label} className="mall-detail-section" id={`${unique}-section-${index}`}>
          <header><h3><Icon name={section.icon} size={19} />{section.label}</h3>
            <button type="button" className="icon-button mall-disclosure" aria-label={`${open[index] ? '收起' : '打开'}${section.label}`}
              aria-expanded={open[index]} aria-controls={`${unique}-body-${index}`} onClick={() => toggle(index)}>
              <Icon name="chevron" size={16} />
            </button>
          </header>
          <div id={`${unique}-body-${index}`} className="mall-section-body" hidden={!open[index]}>{panels[index]}</div>
        </section>)}
      </div>
    </div>}
    {selected && <MallRecordDialog title={selected.type === 'ORDER' ? '商城订单详情' : '跟进记录详情'} onClose={() => setSelected(null)}>
      <CustomerRecordDetail customerId={id} type={selected.type} recordId={selected.id} />
    </MallRecordDialog>}
    {order && <MallRecordDialog title="商城订单详情" onClose={() => setOrder(undefined)}><OrderFacts order={order} /></MallRecordDialog>}
  </dialog>
}
