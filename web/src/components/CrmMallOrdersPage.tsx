import { useRef, useState } from 'react'
import { errorMessage } from '../api/feedback.ts'
import { mallOrdersPath, processMallOrders } from '../api/mallOrders.ts'
import type { MallImportReceipt, MallOrder } from '../api/mallOrders.ts'
import type { MallOrderRow } from '../data/mallOrderWorkbook.ts'
import { CrmSearchField } from './CrmSearchField.tsx'
import { CustomerDetailPage } from './CustomerDetailPage.tsx'
import { CursorControls, MallRecordDialog, OrderFacts, OrderTable } from './MallOrderViews.tsx'
import { displayAmount, ORDER_SAVINGS_LABEL } from '../data/mallMoney.ts'
import { useMallCursorPage } from './useMallCursorPage.ts'
import { Icon } from './Icon.tsx'

type ImportState = { fileName: string; rows: MallOrderRow[]; receipt: MallImportReceipt; needsPreview?: boolean }
const statusLabels = { READY: '可导入', IMPORTED: '已归档', DUPLICATE: '重复', ERROR: '待处理' }

export function CrmMallOrdersPage({ onPendingChange, onImported }: { onPendingChange: (pending: boolean) => void; onImported: () => void }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const pending = useRef(false)
  const [batch, setBatch] = useState<ImportState>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [draft, setDraft] = useState('')
  const [keyword, setKeyword] = useState('')
  const [revision, setRevision] = useState(0)
  const [selectedOrder, setSelectedOrder] = useState<MallOrder>()
  const [selectedCustomer, setSelectedCustomer] = useState<{ id: string; name: string; orderId: string }>()
  const page = useMallCursorPage<MallOrder>(`${mallOrdersPath}?${new URLSearchParams({ limit: '10', keyword })}`, revision)

  async function run(action: () => Promise<void>) {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    onPendingChange(true)
    try { await action() } catch (cause) { setError(errorMessage(cause)) }
    finally { pending.current = false; setBusy(false); onPendingChange(false) }
  }

  async function read(file: File) {
    await run(async () => {
      setBatch(undefined)
      const { readMallOrderWorkbook } = await import('../data/mallOrderWorkbook.ts')
      const rows = await readMallOrderWorkbook(file)
      const receipt = await processMallOrders(rows)
      setBatch({ fileName: file.name, rows, receipt })
    })
  }

  function setSavings(rowNumber: number, savings: string) {
    setBatch(current => current && {
      ...current, needsPreview: true,
      rows: current.rows.map(row => row.rowNumber === rowNumber ? { ...row, savings } : row),
    })
  }

  async function refreshPreview(current: ImportState) {
    await run(async () => {
      const receipt = await processMallOrders(current.rows)
      setBatch({ ...current, receipt, needsPreview: false })
    })
  }

  async function submit(current: ImportState) {
    if (current.needsPreview) return
    await run(async () => {
      const readyRows = new Set(current.receipt.rows.filter(row => row.status === 'READY').map(row => row.rowNumber))
      const result = await processMallOrders(current.rows.filter(row => readyRows.has(row.rowNumber)), true)
      const byRow = new Map(result.rows.map(row => [row.rowNumber, row]))
      const receipt = {
        ...result,
        duplicates: current.receipt.duplicates + result.duplicates,
        errors: current.receipt.errors + result.errors,
        rows: current.receipt.rows.map(row => byRow.get(row.rowNumber) ?? row),
      }
      setBatch({ ...current, receipt })
      if (receipt.imported > 0) {
        setRevision(value => value + 1)
        onImported()
      }
    })
  }

  return <section className="panel mall-orders-page" aria-labelledby="mall-orders-heading">
    <div className="panel-heading">
      <h2 id="mall-orders-heading">订单记录</h2>
      <button className="button primary mall-action" type="button" disabled={busy} onClick={() => fileInput.current?.click()}>
        <Icon name="plus" size={17} />导入商城 Excel
      </button>
      <input ref={fileInput} type="file" accept=".xlsx" hidden aria-label="选择商城 Excel"
        onChange={event => { const file = event.currentTarget.files?.[0]; event.currentTarget.value = ''; if (file) void read(file) }} />
    </div>
    {error && <p className="error-message" role="alert">{error}</p>}
    {!batch && busy && <p className="panel-note" role="status">正在检查 Excel 并匹配已有客户…</p>}
    {batch ? <section className="mall-import-panel" aria-label="商城订单导入">
      <div className="mall-import-header">
        <div><h3>{batch.receipt.submitted ? '导入结果' : '导入预览'}</h3><p>{batch.fileName}</p></div>
        <button className="button secondary" type="button" disabled={busy} onClick={() => { setBatch(undefined); setError('') }}>返回订单列表</button>
      </div>
      <div className="mall-import-summary" role="status">
        <span className="badge customer-tag customer-tag-green">{batch.receipt.submitted ? '已归档' : '可导入'} {batch.receipt.submitted ? batch.receipt.imported : batch.receipt.ready} 条</span>
        <span className="badge customer-tag customer-tag-neutral">重复 {batch.receipt.duplicates} 条</span>
        <span className="badge customer-tag customer-tag-amber">待处理 {batch.receipt.errors} 条</span>
      </div>
      <div className="mall-table-scroll mall-import-scroll">
        <table className="personnel-table mall-preview-table">
          <thead><tr>{['Excel 行', '商城用户 ID', 'CRM 客户 / 会员备注', '订单编号 / 商品', '下单时间', '订单金额', ORDER_SAVINGS_LABEL, '结果'].map(heading =>
            <th key={heading} scope="col">{heading}</th>)}</tr></thead>
          <tbody>{batch.receipt.rows.map((row, index) => <tr key={`${row.rowNumber}-${index}`}>
            <td>{row.rowNumber}</td><td>{row.mallUserId || '—'}</td>
            <td>{row.customerName || '未匹配'}{row.memberName && <small className="mall-secondary">{row.memberName}</small>}</td>
            <td>{row.orderId && row.customerId ? <button type="button" className="text-button" onClick={() => {
              if (row.customerId && row.orderId) setSelectedCustomer({ id: row.customerId, name: row.customerName || '客户详情', orderId: row.orderId })
            }}>{row.orderNumber}</button> : row.orderNumber || '—'}{row.product && <small className="mall-secondary">{row.product}</small>}</td>
            <td>{row.orderedAt || '—'}</td><td>{displayAmount(row.amount)}</td>
            <td>{batch.receipt.submitted || row.status === 'DUPLICATE' ? displayAmount(row.savings) : <input className="mall-savings-input"
              type="text" inputMode="decimal" maxLength={18} disabled={busy} placeholder="未登记"
              aria-label={`第 ${row.rowNumber} 行${ORDER_SAVINGS_LABEL}（元）`}
              value={batch.rows[index]?.savings ?? ''}
              onChange={event => setSavings(row.rowNumber, event.currentTarget.value)} />}</td>
            <td><span className={row.status === 'ERROR' ? 'mall-row-error' : ''}>{statusLabels[row.status]}</span>
              <small className="mall-secondary">{row.message}</small>
              {row.periodStart && <small className="mall-secondary">{row.periodStart} 至 {row.periodEnd}</small>}
            </td>
          </tr>)}</tbody>
        </table>
      </div>
      {!batch.receipt.submitted && <footer className="mall-import-footer">
        <p>{batch.needsPreview ? '已省金额已修改，请重新预检。' : '本单已省金额可直接录入；留空表示未登记。只归档通过校验的订单。'}</p>
        {batch.needsPreview
          ? <button type="button" className="button primary" disabled={busy} onClick={() => void refreshPreview(batch)}>
            {busy ? '正在预检…' : '重新预检'}
          </button>
          : <button type="button" className="button primary" disabled={busy || batch.receipt.ready === 0} onClick={() => void submit(batch)}>
            {busy ? '正在导入…' : `确认导入 ${batch.receipt.ready} 条`}
          </button>}
      </footer>}
    </section> : <>
      <div className="crm-directory-toolbar">
        <CrmSearchField value={draft} query={keyword} onChange={setDraft} onSearch={setKeyword}
          label="搜索订单" placeholder="搜索订单编号、商品、客户姓名或 ID" />
      </div>
      <div className="personnel-table-scroll">
        <OrderTable orders={page.data?.items ?? []} showCustomer onSelect={setSelectedOrder} />
        {page.error ? <p className="service-state" role="alert">{page.error}</p>
          : !page.data ? <p className="service-state" role="status">正在加载订单…</p>
          : page.data.items.length === 0 && <p className="service-state">{keyword ? '没有匹配的商城订单。' : '暂无已归档的商城订单。'}</p>}
      </div>
      <div className="table-footer"><span>本页 {page.data?.items.length ?? 0} 条</span><CursorControls {...page} /></div>
    </>}
    {selectedOrder && <MallRecordDialog title="商城订单详情" onClose={() => setSelectedOrder(undefined)}>
      <p className="mall-record-customer">{selectedOrder.customerName} · {selectedOrder.mallUserId}</p>
      <OrderFacts order={selectedOrder.orderRecord} />
    </MallRecordDialog>}
    {selectedCustomer && <CustomerDetailPage key={selectedCustomer.id} id={selectedCustomer.id} name={selectedCustomer.name}
      initialOrderId={selectedCustomer.orderId} onClose={() => setSelectedCustomer(undefined)}
      onChanged={() => { setRevision(value => value + 1); onImported() }} />}
  </section>
}
