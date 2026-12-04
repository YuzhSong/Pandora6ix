import { useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { customerImportRowErrors, importCustomers } from '../api/customerImport.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportDraftRow, customerImportHeaders, customerImportMaxBytes, customerImportMaxRows, customerImportSourceKey, customerImportTemplate, customerSources, customerTypes, isCustomerMembershipDate, membershipStatuses, previewCustomerImport, previewDemoCustomers, validateCustomerImportRows } from '../data/customerImport.ts'
import type { CustomerImportRecord } from '../data/customerImport.ts'
import type { Person } from '../data/types.ts'
import { CrmOwnerSelect } from './CrmCustomerDialog.tsx'
import { downloadText } from './downloadText.ts'
import { DatePicker } from './DateRangePicker.tsx'
import { Select } from './Select.tsx'
import './customerImport.css'

const newBatchRows = () => [2, 3, 4].map(rowNumber => customerImportDraftRow(rowNumber))
const cellOptions: Record<number, Record<string, string>> = { 1: customerTypes, 2: customerSources, 9: membershipStatuses }

export function CustomerImportPage({ onPendingChange, people }: { onPendingChange: (pending: boolean) => void; people: Person[] }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  const [fileName, setFileName] = useState('')
  const [showingDemo, setShowingDemo] = useState(false)
  const [records, setRecords] = useState(newBatchRows)
  const [serverErrors, setServerErrors] = useState(new Map<number, string>())
  const [duplicateConflict, setDuplicateConflict] = useState(false)
  const [error, setError] = useState('')
  const [result, setResult] = useState<Awaited<ReturnType<typeof importCustomers>> | null>(null)
  const [reading, setReading] = useState(false)
  const [busy, setBusy] = useState(false)
  const [uncertain, setUncertain] = useState(false)
  const [defaultOwner, setDefaultOwner] = useState('')
  const [rowOwners, setRowOwners] = useState(new Map<number, string>())
  const rows = validateCustomerImportRows(records)
  const ownerFor = (rowNumber: number) => rowOwners.get(rowNumber) ?? defaultOwner
  const owners = people.filter(person => person.status !== 'DISABLED' && person.employmentStatus !== 'DEPARTED')
    .map(person => ({ value: person.id, label: `${person.displayName}（${person.loginName}）` }))
  const commands = rows.flatMap(row => {
    if (!row.command) return []
    const ownerUserId = ownerFor(row.rowNumber)
    return [ownerUserId ? { ...row.command, ownerUserId } : row.command]
  })
  const invalidCount = rows.filter(row => row.error || serverErrors.has(row.rowNumber)).length
  const readyCount = commands.filter(command => !serverErrors.has(command.rowNumber)).length
  const hasDraft = commands.length > 0 || invalidCount > 0
  const editable = !reading && !busy && !result && !uncertain
  const canImport = editable && commands.length > 0 && invalidCount === 0
  const displayedRows = result ? rows.filter(row => row.command) : rows

  function resetBatch(next: CustomerImportRecord[]) {
    setFileName('')
    setShowingDemo(false)
    setRecords(next)
    setError('')
    setResult(null)
    setServerErrors(new Map())
    setDuplicateConflict(false)
    setUncertain(false)
    setDefaultOwner('')
    setRowOwners(new Map())
  }

  function setRowOwner(rowNumber: number, owner: string) {
    const changed = new Map(rowOwners)
    if (owner === 'default') changed.delete(rowNumber)
    else changed.set(rowNumber, owner)
    setRowOwners(changed)
    const remaining = new Map(serverErrors)
    if (!duplicateConflict && remaining.delete(rowNumber)) {
      setServerErrors(remaining)
      if (!remaining.size) setError('')
    }
  }

  async function selectFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0]
    event.currentTarget.value = ''
    if (!file || submitting.current || uncertain) return
    if (!file.name.toLowerCase().endsWith('.csv') || file.size > customerImportMaxBytes) {
      setError('请选择不超过 1 MB 的 CSV 文件。')
      return
    }
    setReading(true)
    setError('')
    try {
      const bytes = await file.arrayBuffer()
      let text: string
      try { text = new TextDecoder('utf-8', { fatal: true }).decode(bytes) }
      catch { throw new Error('文件编码无法识别，请另存为 UTF-8 CSV。') }
      resetBatch(previewCustomerImport(text))
      setFileName(file.name)
    } catch (reason) {
      setError(errorMessage(reason))
    } finally {
      setReading(false)
    }
  }

  function reviseRow(record: CustomerImportRecord, cells?: string[]) {
    const revised = cells ? records.map(row => row.rowNumber === record.rowNumber ? { ...record, cells, columnMismatch: false } : row)
      : records.filter(row => row.rowNumber !== record.rowNumber)
    setRecords(revised)
    if (!cells) setRowOwners(previous => {
      const remaining = new Map(previous)
      remaining.delete(record.rowNumber)
      return remaining
    })

    if (!cells || !duplicateConflict || customerImportSourceKey(record.cells, record.generatedSourceId) !== customerImportSourceKey(cells, record.generatedSourceId)) {
      const remaining = new Map(serverErrors)
      remaining.delete(record.rowNumber)
      setServerErrors(remaining)
      if (!remaining.size) setError('')
    }
  }

  async function submit() {
    if (!canImport || submitting.current) return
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
        setError('无法确认导入结果。请先在客户档案中按编号核对，或查看系统日志。')
        setUncertain(true)
      } else setError(rowErrors.size && reason instanceof ApiError ? reason.message : errorMessage(reason))
    } finally {
      submitting.current = false
      setBusy(false)
      onPendingChange(false)
    }
  }

  return <section className="panel customer-import" aria-labelledby="customer-import-title">
    <div className="panel-heading customer-import-heading">
      <h2 id="customer-import-title">客户资料导入</h2>
      <div className="customer-import-actions">
        <a className="button secondary" href="#crm-customers" aria-disabled={busy} onClick={event => { if (busy) event.preventDefault() }}>返回客户档案</a>
        <button type="button" className="button secondary" onClick={() => downloadText('客户资料导入模板.csv', customerImportTemplate(), 'text/csv;charset=utf-8')}>下载 CSV 模板</button>
        <input ref={fileInput} type="file" accept=".csv,text/csv" hidden onChange={event => void selectFile(event)} />
        <button type="button" className="button secondary" disabled={busy || reading || uncertain} onClick={() => fileInput.current?.click()}>{fileName ? '重新选择 CSV' : '选择 CSV 文件'}</button>
        <button type="button" className="button secondary" disabled={busy || reading || uncertain || (hasDraft && !result)} onClick={() => {
          resetBatch(previewDemoCustomers())
          setShowingDemo(true)
        }}>载入演示数据</button>
      </div>
    </div>
    <div className="customer-import-body">
      {fileName && <p className="customer-import-filename">{fileName}</p>}
      {showingDemo && <p>已载入演示数据，确认后写入客户档案。</p>}
      {reading && <p role="status">正在读取文件…</p>}
      {error && <p className="error-message" role="alert">{error}</p>}
      <div className="table-wrap customer-import-table">
        <table>
          <thead><tr>{['行号', ...customerImportHeaders.slice(0, 4).map((label, index) => index < 3 ? `${label} *` : label), '客户负责人', ...customerImportHeaders.slice(4), '校验结果', '操作'].map(label => <th scope="col" key={label}>{label}</th>)}</tr></thead>
          <tbody>{displayedRows.map((row, index) => {
            const issue = row.error ?? serverErrors.get(row.rowNumber)
            const displayNumber = fileName ? row.rowNumber : index + 1
            return <tr key={row.rowNumber}>
              <td>{displayNumber}</td>
              {customerImportHeaders.map((label, field) => {
                const value = row.cells[field] ?? ''
                if (result || uncertain) return <td key={label}>{field === 3 ? row.command?.sourceCustomerId ?? (value || '—') : value || '—'}</td>
                const options = cellOptions[field]
                const fieldLabel = `第 ${displayNumber} 行 ${label}`
                function update(value: string) {
                  const cells = [...row.cells]
                  cells[field] = value
                  reviseRow(row, cells)
                }
                if (field === 10) {
                  const date = value.trim()
                  const invalidDate = date !== '' && !isCustomerMembershipDate(date)
                  const issueId = `crm-import-date-${row.rowNumber}`
                  return <td key={label} className="customer-import-date">
                    <DatePicker label={fieldLabel} value={invalidDate ? '' : date} disabled={!editable} onChange={update}
                      invalid={invalidDate} descriptionId={invalidDate ? issueId : undefined} />
                    {invalidDate && <div className="customer-import-invalid">
                      <small id={issueId}>无效日期 {date}</small>{' '}
                      <button type="button" className="text-button" disabled={!editable} onClick={() => update('')}>清空日期</button>
                    </div>}
                  </td>
                }
                return <td key={label}>{options ? <Select label={fieldLabel} value={value} disabled={!editable} onChange={update} options={[
                  { value: '', label: field === 9 ? '可选' : '请选择' },
                  ...Object.entries(options).map(([code, label]) => ({ value: value === code ? code : label, label })),
                  ...(value && !Object.hasOwn(options, value) && !Object.values(options).includes(value) ? [{ value, label: value }] : []),
                ]} /> : <input aria-label={fieldLabel} value={value} disabled={!editable} onChange={event => update(event.target.value)}
                  placeholder={field === 3 ? row.command?.sourceCustomerId ?? '留空自动生成' : undefined}
                  title={field === 3 ? row.command?.sourceCustomerId : undefined} />}</td>
              }).flatMap((cell, field) => field === 3 ? [cell, <td key="客户负责人" className="customer-import-owner">
                {result || uncertain ? people.find(person => person.id === ownerFor(row.rowNumber))?.displayName ?? '未分配'
                  : <Select label={`第 ${displayNumber} 行 客户负责人`} value={rowOwners.get(row.rowNumber) ?? 'default'}
                    disabled={!editable} onChange={value => setRowOwner(row.rowNumber, value)}
                    options={[{ value: 'default', label: defaultOwner ? `默认：${people.find(person => person.id === defaultOwner)?.displayName ?? '负责人'}` : '使用批次默认' },
                      { value: '', label: '不分配' }, ...owners]} />}
              </td>] : [cell])}
              <td className={issue ? 'customer-import-invalid' : undefined}>{issue ?? (result ? '已导入' : uncertain ? '待核对' : row.command ? '可提交' : '空行')}</td>
              <td><button type="button" className="text-button" aria-label={`从本次导入移除第 ${displayNumber} 行`} disabled={!editable}
                onClick={() => reviseRow(row)}>移除</button></td>
            </tr>
          })}</tbody>
        </table>
      </div>
      <div className="customer-import-actions customer-import-row-tools">
        <label className="crm-department-editor">默认负责人 <CrmOwnerSelect people={people} value={defaultOwner} disabled={!editable} label="默认负责人"
          onChange={value => {
            setDefaultOwner(value)
            if (serverErrors.size && !duplicateConflict) {
              const remaining = new Map([...serverErrors].filter(([rowNumber]) => rowOwners.has(rowNumber)))
              setServerErrors(remaining)
              if (!remaining.size) setError('')
            }
          }} /></label>
        <button type="button" className="button secondary" disabled={!editable || records.length >= customerImportMaxRows} onClick={() => {
          setRecords([...records, customerImportDraftRow((records.at(-1)?.rowNumber ?? 1) + 1)])
        }}>添加一行</button>
        {(hasDraft || fileName || showingDemo || error || defaultOwner || rowOwners.size > 0 || records.length !== 3) && <button type="button" className="button secondary" disabled={busy || reading}
          onClick={() => resetBatch(newBatchRows())}>{result || uncertain ? '开始新批次' : '清空本批次'}</button>}
      </div>
      <footer className="customer-import-footer">
        <span role="status">{result ? `已导入 ${result.importedCount} 条客户资料` : uncertain ? `本批 ${commands.length} 条待核对` : `${readyCount} 条可提交 · ${invalidCount} 行待修正`}</span>
        {result ? <a className="button primary" href="#crm-customers">核对客户档案</a>
          : <button type="button" className="button primary" disabled={!canImport} onClick={() => void submit()}>{busy ? '正在导入…' : '确认导入'}</button>}
      </footer>
    </div>
  </section>
}
