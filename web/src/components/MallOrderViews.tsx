import { useEffect, useRef } from 'react'
import type { ReactNode } from 'react'
import { servicePath, serviceTime, useServiceQuery } from '../api/customerService.ts'
import type { ServiceRecord } from '../api/customerService.ts'
import { mallOrdersPath } from '../api/mallOrders.ts'
import type { MallOrder } from '../api/mallOrders.ts'
import { Icon } from './Icon.tsx'
import { displayAmount, ORDER_SAVINGS_LABEL } from '../data/mallMoney.ts'
import { useMallCursorPage } from './useMallCursorPage.ts'

const orderFields = ['订单编号', '商品信息', '订单金额', '实付金额', ORDER_SAVINGS_LABEL, '订单状态', '支付状态', '下单时间',
  '交易单号', '收货人', '手机号', '收货地址', '快递公司', '快递单号']

export function CursorControls({ page, setPage, canNext }: { page: number; setPage: (delta: number) => void; canNext: boolean }) {
  return <div className="crm-customer-pagination">
    <button className="button secondary" type="button" disabled={page === 1} onClick={() => setPage(-1)}>上一页</button>
    <span>第 {page} 页</span>
    <button className="button secondary" type="button" disabled={!canNext} onClick={() => setPage(1)}>下一页</button>
  </div>
}

export function OrderTable({ orders, showCustomer = false, showSavings = true, onSelect }: {
  orders: MallOrder[]; showCustomer?: boolean; showSavings?: boolean; onSelect: (order: MallOrder) => void
}) {
  return <table className="personnel-table mall-orders-table">
    <thead><tr>{showCustomer && <th scope="col">客户</th>}
      <th scope="col">订单编号</th><th scope="col">商品信息</th><th scope="col">下单时间</th>
      <th scope="col">订单金额</th><th scope="col">实付金额</th>{showSavings && <th scope="col">{ORDER_SAVINGS_LABEL}</th>}<th scope="col">订单状态</th><th scope="col">支付状态</th><th scope="col">查看详情</th>
    </tr></thead>
    <tbody>{orders.map(item => {
      const order = item.orderRecord
      return <tr key={item.id}>{showCustomer && <td>{item.customerName}<small className="mall-secondary">{item.mallUserId}</small></td>}
        <td>{order['订单编号'] || '—'}</td>
        <td>{order['商品信息'] || '—'}</td><td>{serviceTime(item.orderedAt || order['下单时间'])}</td>
        <td>{displayAmount(order['订单金额'])}</td><td>{displayAmount(order['实付金额'])}</td>
        {showSavings && <td>{displayAmount(order[ORDER_SAVINGS_LABEL])}</td>}
        <td>{order['订单状态'] || '—'}</td><td>{order['支付状态'] || '—'}</td>
        <td><button type="button" className="text-button" aria-label={`查看详情：${order['订单编号'] || '商城订单'}`} onClick={() => onSelect(item)}>查看详情</button></td>
      </tr>
    })}</tbody>
  </table>
}

export function CustomerMallOrders({ id, revision, legacy, onSelect }: {
  id: string; revision: number; legacy: Record<string, string>[]; onSelect: (record: Record<string, string>) => void
}) {
  const params = new URLSearchParams({ customerId: id, limit: '10' })
  const page = useMallCursorPage<MallOrder>(`${mallOrdersPath}?${params}`, revision)
  const historical = legacy.flatMap((record, index) => record['订单编号']?.trim() ? [{
    id: `legacy-${index}`, customerId: id, customerName: '', mallUserId: null, counted: false,
    orderedAt: record['下单时间'] ?? '', orderRecord: record,
  }] : [])
  return <>
    {page.error ? <p role="alert" className="error-message">{page.error}</p> : !page.data ? <p className="service-state">正在加载订单…</p>
      : page.data.items.length > 0 ? <>
        <div className="mall-table-scroll"><OrderTable orders={page.data.items} showSavings={false} onSelect={order => onSelect(order.orderRecord)} /></div>
        <div className="mall-pagination"><CursorControls {...page} /></div>
      </> : historical.length === 0 ? <p className="service-state">暂无订单记录。</p> : null}
    {historical.length > 0 && <div className="mall-legacy-orders">
      <h4>历史订单</h4>
      <div className="mall-table-scroll"><OrderTable orders={historical} showSavings={false} onSelect={order => onSelect(order.orderRecord)} /></div>
    </div>}
  </>
}

export function MallRecordDialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const dialog = ref.current
    dialog?.showModal()
    return () => dialog?.close()
  }, [])
  return <dialog ref={ref} className="editor-dialog mall-record-dialog" aria-label={title}
    onCancel={event => { event.stopPropagation(); event.preventDefault(); onClose() }}>
    <header className="dialog-head"><h2>{title}</h2><button type="button" className="icon-button" aria-label="关闭记录详情" onClick={onClose}><Icon name="close" size={18} /></button></header>
    <div className="dialog-body">{children}</div>
  </dialog>
}

export function OrderFacts({ order }: { order: Record<string, string> }) {
  return <dl className="service-facts">
    {orderFields.map(key => <div key={key}><dt>{key}</dt><dd>{key.endsWith('金额') ? displayAmount(order[key]) :
      key === '下单时间' && order[key] ? serviceTime(order[key]) : order[key] || '—'}</dd></div>)}
  </dl>
}

export function CustomerRecordDetail({ customerId, type, recordId }: { customerId: string; type: string; recordId: string }) {
  const result = useServiceQuery<ServiceRecord & { orderRecord?: Record<string, string> }>(
    servicePath(customerId, `/service-records/${encodeURIComponent(type)}/${encodeURIComponent(recordId)}`),
  )
  if (result.error) return <p role="alert" className="error-message">{result.error}</p>
  if (!result.data) return <p className="service-state">正在加载记录…</p>
  const record = result.data
  if (record.orderRecord) return <OrderFacts order={record.orderRecord} />
  const entries = [['发生时间', serviceTime(record.occurredAt)], ['地点', record.location || '未记录'],
    ['填写人', record.recorderName || record.executorName || '未记录'], ['跟进方式', record.method],
    ['跟进内容', record.content], ['客户反馈', record.feedback], ['处理结果', record.outcome]]
  return <dl className="service-facts">{entries.filter(([, value]) => value).map(([label, value]) =>
    <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
}
