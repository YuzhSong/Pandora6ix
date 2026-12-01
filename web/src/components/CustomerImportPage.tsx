import { useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { customerImportRowErrors, importCustomers } from '../api/customerImport.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportHeaders, customerImportMaxBytes, customerImportSourceKey, customerImportTemplate, customerSources, customerTypes, previewCustomerImport, validateCustomerImportRows } from '../data/customerImport.ts'
import type { CustomerImportPreviewRow } from '../data/customerImport.ts'
import type { CsvRecord } from '../data/csvRows.ts'
import { downloadText } from './downloadText.ts'
import { Icon } from './Icon.tsx'
import './customerImport.css'

export function CustomerImportPage({ onPendingChange }: { onPendingChange: (pending: boolean) => void }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  const [fileName, setFileName] = useState('')
  const [rows, setRows] = useState<CustomerImportPreviewRow[]>([])
  const [serverErrors, setServerErrors] = useState(new Map<number, string>())
  const [duplicateConflict, setDuplicateConflict] = useState(false)
  const [edit, setEdit] = useState<CsvRecord | null>(null)
  const [error, setError] = useState('')
  const [result, setResult] = useState<Awaited<ReturnType<typeof importCustomers>> | null>(null)
  const [reading, setReading] = useState(false)
  const [busy, setBusy] = useState(false)
  const invalidCount = rows.filter(row => row.error || serverErrors.has(row.rowNumber)).length
  const canImport = !reading && !busy && !result && !edit && rows.length > 0 && invalidCount === 0

  async function selectFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0]
    event.currentTarget.value = ''
    if (!file || submitting.current) return
    setFileName(file.name)
    setRows([])
    setError('')
    setResult(null)
    setServerErrors(new Map())
    setDuplicateConflict(false)
    setEdit(null)
    if (!file.name.toLowerCase().endsWith('.csv') || file.size > customerImportMaxBytes) {
      setError('请选择不超过 1 MB 的 CSV 文件。')
      return
    }
    setReading(true)
    try {
      const bytes = await file.arrayBuffer()
      let text: string
      try { text = new TextDecoder('utf-8', { fatal: true }).decode(bytes) }
      catch { throw new Error('文件编码无法识别，请另存为 UTF-8 CSV。') }
      setRows(previewCustomerImport(text))
    } catch (reason) {
      setError(errorMessage(reason))
    } finally {
      setReading(false)
    }
  }

  function reviseRow(rowNumber: number, cells?: string[]) {
    const original = rows.find(row => row.rowNumber === rowNumber)
    if (!original) return
    const revised = cells ? rows.map(row => row.rowNumber === rowNumber ? { rowNumber, cells } : row)
      : rows.filter(row => row.rowNumber !== rowNumber)
    setRows(validateCustomerImportRows(revised))
    setEdit(null)

    if (!cells || !duplicateConflict || customerImportSourceKey(original.cells) !== customerImportSourceKey(cells)) {
      const remaining = new Map(serverErrors)
      remaining.delete(rowNumber)
      setServerErrors(remaining)
      if (!remaining.size) setError('')
    }
  }

  async function submit() {
    if (!canImport || submitting.current) return
    const commands = rows.flatMap(row => row.command ? [row.command] : [])
    if (commands.length !== rows.length) return
    submitting.current = true
    onPendingChange(true)
    setBusy(true)
    setError('')
    try {
      setResult(await importCustomers(commands))
    } catch (reason) {
      const rowErrors = customerImportRowErrors(reason)
      setServerErrors(rowErrors)
      setDuplicateConflict(reason instanceof ApiError && reason.code === 'CRM_DUPLICATE_CUSTOMERS')
      if (reason instanceof ApiError && (reason.status === 0 || reason.status >= 500 || reason.code === 'INVALID_RESPONSE')) {
        setError('无法确认导入结果，请在系统日志中核实后再提交。')
        // A lost response can follow a successful commit. Re-selecting the file runs a fresh preview.
        setRows([])
      } else {
        setError(rowErrors.size && reason instanceof ApiError ? reason.message : errorMessage(reason))
      }
    } finally {
      submitting.current = false
      setBusy(false)
      onPendingChange(false)
    }
  }

  return <section className="panel customer-import" aria-labelledby="customer-import-title">
    <div className="panel-heading customer-import-heading">
      <div><h2 id="customer-import-title">客户资料导入</h2><p>每批最多 100 条。请使用 UTF-8 CSV。</p></div>
      <div className="customer-import-actions">
        <button type="button" className="button secondary" onClick={() => downloadText('客户资料导入模板.csv', customerImportTemplate(), 'text/csv;charset=utf-8')}>下载 CSV 模板</button>
        <input ref={fileInput} type="file" accept=".csv,text/csv" hidden onChange={event => void selectFile(event)} />
        <button type="button" className="button secondary" disabled={busy || reading} onClick={() => fileInput.current?.click()}>{fileName ? '重新选择 CSV' : '选择 CSV 文件'}</button>
      </div>
    </div>
    <div className="customer-import-body">
      {fileName && <p className="customer-import-filename">{fileName}</p>}
      {reading && <p role="status">正在读取文件…</p>}
      {error && <p className="error-message" role="alert">{error}</p>}
      {rows.length > 0 && <div className="table-wrap customer-import-table">
        <table>
          <thead><tr>{['文件行', ...customerImportHeaders, '校验结果', '操作'].map(label => <th scope="col" key={label}>{label}</th>)}</tr></thead>
          <tbody>{rows.map(row => {
            const issue = row.error ?? serverErrors.get(row.rowNumber)
            const draft = edit?.rowNumber === row.rowNumber ? edit : null
            return <tr key={row.rowNumber}>
              <td>{row.rowNumber}</td>
              {customerImportHeaders.map((label, index) => <td key={label}>{draft ? <input
                aria-label={`第 ${row.rowNumber} 行 ${label}`}
                autoFocus={index === 0}
                list={index === 1 ? 'crm-customer-types' : index === 2 ? 'crm-customer-sources' : undefined}
                value={draft.cells[index]}
                onChange={event => {
                  const cells = [...draft.cells]
                  cells[index] = event.currentTarget.value
                  setEdit({ rowNumber: draft.rowNumber, cells })
                }}
              /> : row.cells[index] || '—'}</td>)}
              <td className={issue ? 'customer-import-invalid' : undefined}>{draft ? '保存后重新校验' : issue ?? (result ? '已导入' : '可提交')}</td>
              <td><div className="customer-import-row-actions">
                {draft ? <>
                  <button type="button" className="text-button" onClick={() => reviseRow(row.rowNumber, draft.cells)}>保存</button>
                  <button type="button" className="text-button" onClick={() => setEdit(null)}>取消</button>
                </> : !result && <>
                  <button type="button" className="text-button" aria-label={`修正第 ${row.rowNumber} 行`} disabled={busy || !!edit} onClick={() => setEdit({ rowNumber: row.rowNumber, cells: customerImportHeaders.map((_, index) => row.cells[index] ?? '') })}>修正</button>
                  <button type="button" className="text-button" aria-label={`从本次导入移除第 ${row.rowNumber} 行`} disabled={busy || !!edit} onClick={() => reviseRow(row.rowNumber)}>移除</button>
                </>}
              </div></td>
            </tr>
          })}</tbody>
        </table>
      </div>}
      <datalist id="crm-customer-types">{Object.values(customerTypes).map(value => <option key={value} value={value} />)}</datalist>
      <datalist id="crm-customer-sources">{Object.values(customerSources).map(value => <option key={value} value={value} />)}</datalist>
      {!fileName && <div className="customer-import-empty"><Icon name="people" size={24} /><p>客户类型填写个人或企业。来源填写线上商城、票务、线下活动或其他。</p></div>}
      {fileName && !rows.length && !reading && !error && <p role="status">本次导入没有剩余记录。请选择 CSV 重新预览。</p>}
      {rows.length > 0 && <footer className="customer-import-footer">
        <span role="status">{result ? `已导入 ${result.importedCount} 条客户资料` : `共 ${rows.length} 行 · ${invalidCount} 行待修正`}</span>
        {result ? <a className="button primary" href="#crm-customers">核对客户档案</a>
          : <button type="button" className="button primary" disabled={!canImport} onClick={() => void submit()}>{busy ? '正在导入…' : '确认导入'}</button>}
      </footer>}
    </div>
  </section>
}
