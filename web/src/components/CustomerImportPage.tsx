import { useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { customerImportRowErrors, importCustomers } from '../api/customerImport.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportMaxBytes, validateCustomerImportRows } from '../data/customerImport.ts'
import type { CustomerImportRecord } from '../data/customerImport.ts'
import type { Person } from '../data/types.ts'
import { mallHeaders, retainedCustomerHeaders, readMallCsv, readMallWorkbook } from '../data/mallCustomerImport.ts'
import { downloadText } from './downloadText.ts'
import './customerImport.css'

export function CustomerImportPage({ onPendingChange }: { onPendingChange: (pending: boolean) => void; people: Person[] }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const pending = useRef(false)
  const [fileName,setFileName] = useState('')
  const [records,setRecords] = useState<CustomerImportRecord[]>([])
  const [reading,setReading] = useState(false)
  const [busy,setBusy] = useState(false)
  const [error,setError] = useState('')
  const [serverErrors,setServerErrors] = useState(new Map<number,string>())
  const [receipt,setReceipt] = useState<Awaited<ReturnType<typeof importCustomers>> | null>(null)
  const [uncertain,setUncertain] = useState(false)
  const rows = validateCustomerImportRows(records)
  const commands = rows.flatMap(row => row.command ? [row.command] : [])
  const invalid = rows.some(row => row.error || serverErrors.has(row.rowNumber))
  const headers = [...mallHeaders,...retainedCustomerHeaders]
  function reset() { setRecords([]); setFileName(''); setReceipt(null); setUncertain(false); setError(''); setServerErrors(new Map()) }
  async function selectFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0]; event.currentTarget.value = ''
    if (!file || pending.current || uncertain) return
    if (!/\.(csv|xlsx)$/i.test(file.name) || file.size > customerImportMaxBytes) { setError('请选择不超过 1 MB 的商城 CSV 或 XLSX 文件。'); return }
    setReading(true); setError('')
    try {
      const bytes = await file.arrayBuffer()
      const next = /\.xlsx$/i.test(file.name) ? await readMallWorkbook(bytes) : await readMallCsv(new TextDecoder('utf-8',{fatal:true}).decode(bytes))
      reset(); setRecords(next); setFileName(file.name)
    } catch (cause) { setError(errorMessage(cause)) }
    finally { setReading(false) }
  }
  async function submit() {
    if (pending.current || reading || invalid || !commands.length || receipt || uncertain) return
    pending.current = true; setBusy(true); setError(''); onPendingChange(true)
    try { setReceipt(await importCustomers(commands)) }
    catch (cause) {
      setServerErrors(customerImportRowErrors(cause)); setError(errorMessage(cause))
      if (cause instanceof ApiError && (cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')) { setUncertain(true); setError('无法确认导入结果，请先在客户档案中核对后开始新批次。') }
    } finally { pending.current = false; setBusy(false); onPendingChange(false) }
  }
  return <section className="panel customer-import" aria-labelledby="customer-import-title">
    <div className="panel-heading"><h2 id="customer-import-title">客户资料导入</h2><div className="customer-import-actions">
      <a className="button secondary" href="#crm-customers" onClick={event => {if(busy)event.preventDefault()}}>返回客户档案</a>
      <button className="button secondary" type="button" onClick={() => downloadText('商城会员与订单模板.csv',headers.join(',')+'\r\n','text/csv;charset=utf-8')}>下载 CSV 模板</button>
      <input ref={fileInput} type="file" accept=".csv,.xlsx" hidden onChange={event => void selectFile(event)} />
      <button className="button primary" type="button" disabled={busy || reading || uncertain} onClick={() => fileInput.current?.click()}>选择 CSV / 商城 Excel</button>
    </div></div>
    <div className="customer-import-body"><p>使用老师提供的商城表格。客户类型、来源、会员编号、会员等级、邮箱可作为附加列；客户类型默认个人，来源默认线上商城。导入后保持未分配。</p>
      {fileName && <p>{fileName} · {records.length} 位客户 · {records.reduce((sum,row)=>sum+(row.mallRecords?.length ?? 0),0)} 条订单记录</p>}
      {reading && <p role="status">正在读取文件…</p>}{error && <p className="error-message" role="alert">{error}</p>}
      {rows.map(row => <details key={row.rowNumber} className="customer-import-preview" open={!!row.error || serverErrors.has(row.rowNumber)}>
        <summary>{row.cells[0]} · {row.mallRecords?.length ?? 0} 条订单{row.error || serverErrors.get(row.rowNumber) ? ' · 需要修正' : ' · 可导入'}</summary>
        {(row.error || serverErrors.get(row.rowNumber)) && <p role="alert">第 {row.rowNumber} 行：{row.error || serverErrors.get(row.rowNumber)}</p>}
        <dl className="detail-grid">{retainedCustomerHeaders.map((label,index) => <div key={label}><dt>{label}</dt><dd>{row.cells[[1,2,7,8,6][index]] || '—'}</dd></div>)}</dl>
        <div className="table-wrap"><table className="mall-import-table"><thead><tr>{mallHeaders.map(label=><th key={label}>{label}</th>)}</tr></thead><tbody>
          {row.mallRecords?.map((record,index)=><tr key={index}>{mallHeaders.map(label=><td key={label}>{record[label] || '—'}</td>)}</tr>)}
        </tbody></table></div>
        <button type="button" className="text-button" disabled={busy || !!receipt || uncertain} onClick={()=>setRecords(previous=>previous.filter(record=>record.rowNumber!==row.rowNumber))}>从本批移除这位客户</button>
      </details>)}
      {!records.length && !reading && <p className="empty-state">选择文件后，在这里核对会员信息和订单明细。</p>}
      <footer className="customer-import-footer"><span role="status">{receipt ? `已导入 ${receipt.importedCount} 位客户` : uncertain ? '结果待核对' : `${commands.length} 位客户可提交${invalid ? '，请先修正错误' : ''}`}</span>
        <div className="customer-import-actions"><button className="button secondary" type="button" disabled={busy || reading} onClick={reset}>开始新批次</button>
          {receipt ? <a className="button primary" href="#crm-customers">查看客户档案</a> : <button className="button primary" type="button" disabled={busy || reading || invalid || !commands.length || uncertain} onClick={()=>void submit()}>{busy ? '正在导入…' : '确认导入'}</button>}
        </div></footer>
    </div>
  </section>
}
