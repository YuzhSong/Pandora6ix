import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { errorMessage } from '../api/feedback.ts'
import { processMallOrders } from '../api/mallOrders.ts'
import type { MallImportResult } from '../api/mallOrders.ts'
import { displayAmount, ORDER_SAVINGS_LABEL } from '../data/mallMoney.ts'
import type { MallOrderRow } from '../data/mallOrderWorkbook.ts'

export function CustomerManualOrder({ mallUserId, onImported }: { mallUserId: string; onImported: () => void }) {
  const [open, setOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [receipt, setReceipt] = useState<MallImportResult>()
  const pending = useRef(false)

  async function check(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const row = {
      rowNumber: 2,
      values: {
        用户名称: mallUserId,
        订单编号: String(form.get('number') ?? ''),
        商品信息: String(form.get('product') ?? ''),
        下单时间: String(form.get('date') ?? ''),
        订单金额: String(form.get('amount') ?? ''),
        实付金额: String(form.get('paidAmount') ?? ''),
        订单状态: String(form.get('status') ?? ''),
        支付状态: String(form.get('payment') ?? ''),
      },
      savings: String(form.get('savings') ?? ''),
    }
    await run(row, receipt?.status === 'READY')
  }

  async function run(row: MallOrderRow, submit: boolean) {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    try {
      const result = (await processMallOrders([row], submit)).rows[0]
      if (!result) throw new Error('没有收到订单校验结果，请重试。')
      setReceipt(result)
      if (result.status === 'IMPORTED') onImported()
    } catch (cause) {
      setError(errorMessage(cause))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  function toggle() {
    setReceipt(undefined)
    setError('')
    setOpen(value => !value)
  }

  return <div className="mall-manual-order">
    <button className="button secondary" type="button" disabled={busy} onClick={toggle}>{open ? '收起订单录入' : '录入订单'}</button>
    {open && <form aria-label="录入商城订单" onSubmit={event => void check(event)} onChange={() => { setReceipt(undefined); setError('') }}>
      <fieldset className="field-grid" disabled={busy || receipt?.status === 'IMPORTED'}>
        <legend>商城订单</legend>
        <label>订单编号<input name="number" maxLength={128} required /></label>
        <label>商品信息<input name="product" maxLength={2000} required /></label>
        <label>下单时间（北京时间）<input name="date" type="datetime-local" required /></label>
        <label>订单金额（元）<input name="amount" inputMode="decimal" maxLength={18} pattern="[0-9]{1,15}(\.[0-9]{1,2})?" required /></label>
        <label>实付金额（元）<input name="paidAmount" inputMode="decimal" maxLength={18} pattern="[0-9]{1,15}(\.[0-9]{1,2})?" /></label>
        <label>{ORDER_SAVINGS_LABEL}（元）<input name="savings" inputMode="decimal" maxLength={18} pattern="[0-9]{1,15}(\.[0-9]{1,2})?" placeholder="没有优惠填 0" required /></label>
        <label>订单状态<select name="status" aria-label="订单状态" required defaultValue="">
          <option value="" disabled>请选择</option>
          {['已完成', '已支付', '待发货', '已发货', '待收货', '交易成功', '待付款', '已取消', '已退款'].map(value => <option key={value}>{value}</option>)}
        </select></label>
        <label>支付状态<select name="payment" aria-label="支付状态" required defaultValue="">
          <option value="" disabled>请选择</option>
          {['已支付', '待支付', '已退款'].map(value => <option key={value}>{value}</option>)}
        </select></label>
      </fieldset>
      {error && <p className="error-message" role="alert">{error}</p>}
      {receipt && <p className="service-state" role="status">
        {receipt.message}
        {receipt.status === 'READY' && <>{' · '}{receipt.periodStart} 至 {receipt.periodEnd}{' · 已省：'}{displayAmount(receipt.savings)}</>}
      </p>}
      {receipt?.status === 'IMPORTED'
        ? <button type="button" className="button secondary" onClick={toggle}>完成</button>
        : <button type="submit" className="button primary" disabled={busy || receipt?.status === 'DUPLICATE'}>
          {busy ? '处理中…' : receipt?.status === 'READY' ? '确认归档' : '检查重复并预检'}
        </button>}
    </form>}
  </div>
}
