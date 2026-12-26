import { useEmployeeLabel } from '../CrmPeopleContext.ts'
import { lazy, Suspense, useDeferredValue, useMemo, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { apiClient } from '../../api/config.ts'
import { ApiError } from '../../api/client.ts'
import { errorMessage } from '../../api/feedback.ts'
import { DatePicker } from '../DateRangePicker.tsx'
import { OrganizationGroups } from '../OrganizationGroups.tsx'
import { Select } from '../Select.tsx'
import { Icon } from '../Icon.tsx'
import type { OrgUnit, Person } from '../../data/types.ts'
import type { PersonnelContractImport } from '../../data/types.ts'
import { crmPath, useCrmQuery } from './api.ts'
import type { Labels, Row } from './api.ts'
import { contractTextFields, extractContractFields, parseMonthlySalary } from './contractFields.ts'
import type { ContractCandidates } from './contractFields.ts'
import { CrmDialog, Detail, Pagination, RecordForm, RecordTable, RequestState } from './shared.tsx'
import './crm.css'

const ContractPdfPreview = lazy(() => import('./ContractPdfPreview.tsx'))
const ContractWordPreview = lazy(() => import('./ContractWordPreview.tsx'))
const maxContractBytes = 10 * 1024 * 1024
const salaryAmount = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 2 })

type Contract = Row & {
  orgUnitId?: string | null;
  employeeUserId: string | null; employeeName: string; title: string; startDate: string; endDate: string;
  signerName?: string | null; jobTitle?: string | null; duties?: string | null;
  workLocation?: string | null; compensation?: string | null; monthlySalary?: number | null;
  expiry: string; notes: string | null; attachmentName: string | null; departmentId?: string | null; departmentName?: string | null;
}
const expiries: Labels = { EXPIRING: '30 天内到期', EXPIRED: '已到期', ACTIVE: '有效', UPCOMING: '未开始' }
type ContractEmployee = Pick<Person, 'id' | 'displayName' | 'loginName'>

export function personnelContractImport(form: FormData): PersonnelContractImport {
  const file = selectedContract(form, true)!
  const keys = [...contractTextFields.map(field => field.key), 'startDate', 'endDate', 'notes']
  const fields = Object.fromEntries(keys.map(key => [key, String(form.get(key) ?? '').trim()]))
  if (!fields.title || !fields.startDate || !fields.endDate) throw new Error('请填写合同名称、开始日期和到期日期。')
  if (fields.endDate < fields.startDate) throw new Error('到期日期不能早于开始日期。')
  const monthlySalary = parseMonthlySalary(String(form.get('monthlySalary') ?? ''))
  return { file, fields, monthlySalary }
}
const columns = [
  { label: '合同', value: (row: Contract) => row.title },
  { label: '签约人', value: (row: Contract) => row.signerName || row.employeeName },
  { label: '岗位', value: (row: Contract) => row.jobTitle },
  { label: '归属部门', value: (row: Contract) => row.departmentName || '未分配部门' },
  { label: '开始日期', value: (row: Contract) => row.startDate },
  { label: '到期日期', value: (row: Contract) => row.endDate },
  { label: '状态', value: (row: Contract) => <strong className={row.expiry === 'EXPIRED' || row.expiry === 'EXPIRING' ? 'crm-warning' : undefined}>{expiries[row.expiry]}</strong> },
  { label: '附件', value: (row: Contract) => row.attachmentName ? '已归档' : '未上传' },
]

function selectedContract(form: FormData, required = false) {
  const file = form.get('file')
  if (!(file instanceof File) || !file.name) {
    if (required) throw new Error('请先选择要保存的合同文件。')
    return null
  }
  if (!file.size || file.size > maxContractBytes || !/\.(pdf|docx?)$/i.test(file.name)) throw new Error('请选择 PDF、DOC 或 DOCX 合同，附件不能超过 10 MiB。')
  return file
}

function contractError(cause: unknown) {
  if (cause instanceof ApiError && cause.status === 413) return '文件超过当前服务允许的上传大小，请压缩 PDF 后重试。'
  return errorMessage(cause)
}

async function saveContract(form: FormData, record: Contract) {
  const { monthlySalary: salaryInput, ...fields } = Object.fromEntries(form)
  const monthlySalary = parseMonthlySalary(String(salaryInput ?? ''))
  if (!record.employeeUserId) throw new Error('该历史档案没有所属员工，暂不能编辑。')
  if (!fields.startDate || !fields.endDate) throw new Error('请选择合同开始日期和到期日期。')
  if (String(fields.endDate) < String(fields.startDate)) throw new Error('到期日期不能早于开始日期。')
  return apiClient.request<Contract>(crmPath('contracts/' + record.id), {
    method: 'PUT', body: { ...fields, employeeUserId: record.employeeUserId, version: record.version,
      monthlySalary, ...(monthlySalary === undefined && record.monthlySalary != null ? { clearMonthlySalary: true } : {}) },
  })
}

export function ContractsPage({ people, refresh, units, employeeId }: { people: ContractEmployee[]; refresh: unknown; units: OrgUnit[]; employeeId?: string }) {
  const [search, setSearch] = useState('')
  const [expiry, setExpiry] = useState('')
  const [attachment, setAttachment] = useState('')
  const [view, setView] = useState<'list' | 'organization'>('list')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [savedRecord, setSavedRecord] = useState<Contract | null>(null)
  const [notice, setNotice] = useState('')
  const key = useMemo(() => ({ refresh, revision }), [refresh, revision])
  const query = useDeferredValue(search)
  const filterKey = JSON.stringify([query, expiry, attachment])
  const detail = useCrmQuery<Contract>(selected && crmPath('contracts/' + selected), key)
  const record = detail.data ?? (savedRecord?.id === selected ? savedRecord : undefined)

  function openContract(id: string | null) {
    setNotice('')
    setSavedRecord(null)
    setEditing(false)
    setSelected(id)
  }

  function updateContract(saved: Contract, message: string) {
    setSavedRecord(saved)
    setNotice(message)
    setRevision(previous => previous + 1)
  }

  return <section className="panel contract-directory" aria-label="合同档案">
    <div className="filters contract-directory-filters">
      {!employeeId && <label className="search-box"><Icon name="search" size={18} />
        <input aria-label="搜索合同或签约人" placeholder="搜索合同或签约人" type="search" maxLength={128} value={search} onChange={event => setSearch(event.target.value)} />
      </label>}
      <Select label="到期状态" value={expiry} options={[
        { value: '', label: '全部到期状态' }, ...Object.entries(expiries).map(([value, label]) => ({ value, label })),
      ]} onChange={setExpiry} />
      <Select label="附件状态" value={attachment}
        options={[{ value: '', label: '全部附件状态' }, { value: 'true', label: '已归档' }, { value: 'false', label: '未上传' }]}
        onChange={setAttachment} />
      {(search || expiry || attachment) && <button type="button" className="text-button" onClick={() => { setSearch(''); setExpiry(''); setAttachment('') }}>重置筛选</button>}
    </div>
    {!employeeId && <div className="personnel-view-switch" role="group" aria-label="合同视图">
      <button type="button" className="button secondary" aria-pressed={view === 'list'} onClick={() => setView('list')}>列表</button>
      <button type="button" className="button secondary" aria-pressed={view === 'organization'} onClick={() => setView('organization')}>按组织</button>
    </div>}
    {view === 'list' ? <ContractList key={filterKey} query={query} expiry={expiry} attachment={attachment} refresh={key} employeeId={employeeId} onOpen={openContract} /> :
      <div className="contract-department-groups">
        <OrganizationGroups units={units} renderRecords={orgUnitId =>
          <ContractList key={filterKey} query={query} expiry={expiry} attachment={attachment} refresh={key} orgUnitId={orgUnitId} onOpen={openContract} />} />
      </div>}
    {selected && <CrmDialog title="合同详情" wide className="contract-detail-dialog" onClose={() => openContract(null)}
      headerAction={record?.employeeUserId && !editing && <button className="button secondary" type="button" onClick={() => { setNotice(''); setEditing(true) }}>编辑合同</button>}>
      <RequestState loading={!record} error={detail.error} />
      {record && <div className="contract-detail-layout">
        <div className="contract-detail-metadata">
          {editing ? <RecordForm<Contract> path="contracts" title="编辑合同" inline onClose={() => setEditing(false)}
            save={form => saveContract(form, record)} onSaved={saved => {
              setEditing(false)
              updateContract(saved, '合同信息已保存。')
            }}>
            <ContractFields people={people} record={record} lockedEmployeeId={record.employeeUserId ?? undefined} />
          </RecordForm> : <Detail values={[[ '合同', record.title ], [ '签约人', record.signerName || record.employeeName ],
            [ '员工账号', record.employeeUserId ? (people.find(person => person.id === record.employeeUserId)?.loginName ?? record.employeeName) : '未记录' ],
            [ '归属部门', record.departmentName || '未分配部门' ],
            [ '开始日期', record.startDate ], [ '到期日期', record.endDate ],
            [ '到期状态', expiries[record.expiry] ], [ '岗位', record.jobTitle ], [ '工作地点', record.workLocation ],
            [ '月薪（元/月）', record.monthlySalary == null ? null : salaryAmount.format(record.monthlySalary) ],
            [ '劳务内容与职责', record.duties ], [ '报酬与结算', record.compensation ], [ '备注', record.notes ]]} />}
          {notice && <p role="status">{notice}</p>}
        </div>
        <Attachment key={record.id + ':' + record.version} record={record} onRefresh={message => {
          setSavedRecord(null)
          setNotice(message)
          setRevision(previous => previous + 1)
        }} />
      </div>}
    </CrmDialog>}

  </section>
}

function ContractList({ query, expiry, attachment, orgUnitId = '', refresh, onOpen, employeeId }: {
  query: string; expiry: string; attachment: string; orgUnitId?: string; refresh: unknown; onOpen: (id: string) => void; employeeId?: string
}) {
  const [offset, setOffset] = useState(0)
  const result = useCrmQuery<Contract[]>(crmPath('contracts', { q: query, expiry, hasAttachment: attachment, offset, orgUnitId, employeeUserId: employeeId ?? '' }), refresh)
  if (employeeId && result.data?.some(row => row.employeeUserId !== employeeId)) {
    return <RequestState loading={false} error="未能核对人员合同，请确认后端已更新后再试。" />
  }
  const expectedOrg = orgUnitId === 'unassigned' ? null : orgUnitId
  if (orgUnitId && result.data?.some(row => row.orgUnitId !== expectedOrg)) {
    return <RequestState loading={false} error="未能核对合同的组织，请确认后端已更新后再试。" />
  }
  return <div className="contract-list-results">
    <RequestState loading={!result.data} error={result.error} />
    {result.data && <RecordTable columns={orgUnitId ? columns.filter(column => column.label !== '归属部门') : columns} rows={result.data} onOpen={onOpen} directory />}
    <Pagination offset={offset} onChange={setOffset} count={result.data?.length} />
  </div>
}

export function ContractFields({ people, record, lockedEmployeeId, creatingPerson = false, personnelName, personnelJobTitle, onPersonnelExtracted, onReadingChange }: {
  people: ContractEmployee[]; record?: Contract; lockedEmployeeId?: string; creatingPerson?: boolean; personnelName?: string; personnelJobTitle?: string; onPersonnelExtracted?: (values: ContractCandidates) => void; onReadingChange?: (reading: boolean) => void
}) {
  const [employee] = useState(lockedEmployeeId ?? record?.employeeUserId ?? '')
  const [start, setStart] = useState(record?.startDate ?? '')
  const [end, setEnd] = useState(record?.endDate ?? '')
  const [fields, setFields] = useState<ContractCandidates>(() => Object.fromEntries(
    contractTextFields.map(({ key }) => [key, record?.[key] ?? '']),
  ))
  const [monthlySalary, setMonthlySalary] = useState(record?.monthlySalary == null ? '' : String(record.monthlySalary))
  const autoFilled = useRef<ContractCandidates>({})
  const [detectedSigner, setDetectedSigner] = useState('')
  const [message, setMessage] = useState('')
  const [reading, setReading] = useState(false)
  const generation = useRef(0)
  const inputText = useRef<HTMLTextAreaElement>(null)
  const employeeLabel=useEmployeeLabel()
  const employeeOptions = people.map(person => ({ value: person.id, label: employeeLabel(person) }))
  if (record?.employeeUserId && !employeeOptions.some(option => option.value === record.employeeUserId)) {
    employeeOptions.unshift({ value: record.employeeUserId, label: employeeLabel({id:record.employeeUserId,displayName:record.employeeName}) })
  }

  function showCandidates(text: string) {
    const extracted = extractContractFields(text)
    const previousAuto = autoFilled.current
    setFields(previous => {
      const next = { ...previous }
      for (const { key } of contractTextFields) {
        if (!next[key]?.trim() || next[key] === previousAuto[key]) next[key] = extracted[key] ?? ''
      }
      return next
    })
    setMonthlySalary(previous => !previous || previous === previousAuto.monthlySalary ? extracted.monthlySalary ?? '' : previous)
    setStart(previous => !previous || previous === previousAuto.startDate ? extracted.startDate ?? '' : previous)
    setEnd(previous => !previous || previous === previousAuto.endDate ? extracted.endDate ?? '' : previous)
    onPersonnelExtracted?.(extracted)
    autoFilled.current = extracted
    setDetectedSigner(extracted.signerName ?? '')
    const { identityWarning, ...candidates } = extracted
    const count = Object.values(candidates).filter(Boolean).length
    const required = [['signerName', '签约人'], ['startDate', '开始日期'], ['endDate', '到期日期']] as const
    const missing = required.filter(([key]) => !extracted[key]).map(([, label]) => label)
    const summary = count
      ? `已识别 ${count} 项${missing.length ? ` · 待补充${missing.join('、')}` : ''}`
      : '未识别到有效内容。'
    setMessage([summary, identityWarning].filter(Boolean).join(' · '))
  }

  async function inspectContract(file: File | null, useArchived = false) {
    const current = ++generation.current
    setMessage('')
    const shouldRead = Boolean(file || useArchived)
    setReading(shouldRead)
    onReadingChange?.(shouldRead)
    if (!shouldRead) return
    try {
      if (file && (!file.size || file.size > maxContractBytes || !/\.(pdf|docx?)$/i.test(file.name))) throw new Error('请选择 10 MiB 以内的 PDF、DOC 或 DOCX 合同。')
      const source = file ?? await apiClient.request<Blob>(crmPath('contracts/' + record?.id + '/attachment'), { responseFormat: 'blob' })
      const pdf = /\.pdf$/i.test(file?.name ?? record?.attachmentName ?? '')
      let text: string
      if (pdf) {
        const { readContractPdfText } = await import('./contractPdf.ts')
        text = await readContractPdfText(source)
      } else {
        const body = new FormData()
        body.append('file', source, file?.name ?? record?.attachmentName ?? 'contract.docx')
        const result = await apiClient.request<{ text: string }>(crmPath('contracts/extract-word'), { method: 'POST', body })
        text = result.text
      }
      if (current === generation.current) showCandidates(text)
    } catch (cause) {
      if (current === generation.current) setMessage('提取失败。' + errorMessage(cause))
    } finally {
      if (current === generation.current) { setReading(false); onReadingChange?.(false) }
    }
  }


  return <>
    <div className="crm-wide contract-extraction">
      {!record && <ContractFilePicker onSelect={file => void inspectContract(file)} />}
      {record?.attachmentName && <button type="button" className="button secondary" disabled={reading} onClick={() => void inspectContract(null, true)}>从已归档合同提取</button>}
      <details>
        <summary>粘贴正文</summary>
        <label>合同正文<textarea ref={inputText} rows={4} maxLength={60000} /></label>
        <button className="button secondary" type="button" onClick={() => {
          generation.current++
          setReading(false)
          onReadingChange?.(false)
          showCandidates(inputText.current?.value ?? '')
        }}>提取字段</button>
      </details>
      {(reading || message) && <p role="status">{reading ? '正在读取合同文字…' : message}</p>}

    </div>
    <label>合同名称<input name="title" required maxLength={128} value={fields.title ?? ''} onChange={event => setFields({ ...fields, title: event.target.value })} /></label>
    {personnelName === undefined ? <label>签约人姓名<input name="signerName" required={!employee} maxLength={128} value={fields.signerName ?? ''}
      onChange={event => setFields({ ...fields, signerName: event.target.value })} /></label> : <>
      <input type="hidden" name="signerName" value={personnelName} />
      <input type="hidden" name="jobTitle" value={personnelJobTitle ?? ''} />
      {detectedSigner && personnelName && detectedSigner !== personnelName.trim() &&
        <p className="crm-wide crm-warning" role="status">姓名不一致 · 合同“{detectedSigner}” · 人员“{personnelName}”</p>}
    </>}
    <input type="hidden" name="employeeUserId" value={employee} />
    <input type="hidden" name="startDate" value={start} />
    <input type="hidden" name="endDate" value={end} />
    {!creatingPerson && <label>员工账号<input readOnly value={employeeOptions.find(option => option.value === employee)?.label ?? '未记录'} /></label>}
    <label>开始日期<DatePicker label="开始日期" value={start} onChange={setStart} /></label>
    <label>到期日期<DatePicker label="到期日期" value={end} onChange={setEnd} /></label>
    {contractTextFields.slice(2).filter(({ key }) => key !== 'jobTitle' || personnelName === undefined).map(({ key, label, limit }) => {
      const long = key === 'duties' || key === 'compensation'
      const control = { name: key, maxLength: limit, value: fields[key] ?? '',
        onChange: (event: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setFields({ ...fields, [key]: event.target.value }) }
      return <label key={key} className={long ? 'crm-wide' : undefined}>{label}
        {long ? <textarea {...control} /> : <input {...control} />}
      </label>
    })}
    <label>月薪（元/月）<input name="monthlySalary" inputMode="decimal" maxLength={13}
      placeholder="可选，例如 5000.00" value={monthlySalary} onChange={event => setMonthlySalary(event.target.value)} /></label>
    <label className="crm-wide">备注<textarea name="notes" maxLength={2000} defaultValue={record?.notes || ''} /></label>
  </>
}

function ContractFilePicker({ disabled = false, onSelect }: { disabled?: boolean; onSelect?: (file: File | null) => void }) {
  const input = useRef<HTMLInputElement>(null)
  const [name, setName] = useState('')
  return <div className="contract-file-picker">
    <span>合同附件（PDF / Word，最多 10 MiB）</span>
    <div className="contract-file-actions">
      <input ref={input} name="file" type="file" accept=".pdf,.doc,.docx,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document" hidden disabled={disabled}
        onChange={event => {
          const file = event.currentTarget.files?.[0] ?? null
          setName(file?.name ?? '')
          onSelect?.(file)
        }} />
      <button className="button secondary" type="button" disabled={disabled} onClick={() => input.current?.click()}>选择合同文件</button>
      {name && <><span>{name}</span><button className="text-button" type="button" disabled={disabled} onClick={() => {
        if (input.current) input.current.value = ''
        setName('')
        onSelect?.(null)
      }}>取消选择</button></>}
    </div>
  </div>
}

function Attachment({ record, onRefresh }: { record: Contract; onRefresh: (message: string) => void }) {
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [preview, setPreview] = useState(false)
  const [attachmentFile, setAttachmentFile] = useState<File | null>(null)
  const attachmentInput = useRef<HTMLInputElement>(null)
  const [error, setError] = useState('')
  const path = 'contracts/' + record.id + '/attachment'

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    const form = new FormData(event.currentTarget)
    pending.current = true
    setBusy(true)
    setError('')
    try {
      selectedContract(form, true)
      const saved = await apiClient.request<Contract>(crmPath(path, { version: record.version }), { method: 'PUT', body: form })
      if (saved?.id !== record.id || !saved.attachmentName || saved.version !== record.version + 1) {
        throw new ApiError('附件保存结果无法确认。', 200, 'INVALID_RESPONSE')
      }
      onRefresh('合同附件已保存。')
    } catch (cause) {
      if (cause instanceof ApiError && (cause.code === 'VERSION_CONFLICT' || cause.code === 'INVALID_RESPONSE' || cause.status === 0 || cause.status >= 500)) {
        onRefresh('请核对下面显示的附件；如果尚未保存，请重新选择合同文件。')
      } else setError(contractError(cause))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }
  async function download() {
    setBusy(true)
    setError('')
    try {
      const file = await apiClient.request<Blob>(crmPath(path), { responseFormat: 'blob' })
      const url = URL.createObjectURL(file)
      const link = document.createElement('a')
      link.href = url
      link.download = record.attachmentName ?? 'contract.pdf'
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (cause) {
      setError(errorMessage(cause))
    } finally {
      setBusy(false)
    }
  }
  return <section className="contract-detail-attachment" aria-label="合同附件">
    <h3>合同附件</h3>
    <div className="contract-attachment-row">
      <div className="contract-attachment-summary">
        <strong>当前附件</strong>
        <span>{record.attachmentName || '尚未上传附件'}</span>
      </div>
      {record.attachmentName && <div className="contract-attachment-buttons">
        {/\.(pdf|docx?)$/i.test(record.attachmentName) && <button className="button secondary" type="button" aria-expanded={preview} disabled={busy} onClick={() => setPreview(open => !open)}>{preview ? '收起预览' : /\.pdf$/i.test(record.attachmentName) ? '预览 PDF' : '预览 Word'}</button>}
        <button className="button secondary" type="button" disabled={busy} onClick={() => void download()}>下载原文件</button>
      </div>}
    </div>
    <form className="contract-attachment-row" onSubmit={event => void upload(event)}>
      <div className="contract-attachment-summary">
        <strong>{record.attachmentName ? '替换附件' : '上传附件'}</strong>
        <span>{attachmentFile?.name || 'PDF / Word，最多 10 MiB'}</span>
        {attachmentFile && <button className="text-button" type="button" disabled={busy} onClick={() => {
          if (attachmentInput.current) attachmentInput.current.value = ''
          setAttachmentFile(null)
        }}>取消选择</button>}
      </div>
      <div className="contract-attachment-buttons">
        <input ref={attachmentInput} name="file" type="file" accept=".pdf,.doc,.docx" hidden disabled={busy || !record.employeeUserId}
          onChange={event => setAttachmentFile(event.currentTarget.files?.[0] ?? null)} />
        <button className="button secondary" type="button" disabled={busy || !record.employeeUserId} onClick={() => attachmentInput.current?.click()}>选择合同文件</button>
        <button className="button primary" type="submit" disabled={busy || !record.employeeUserId || !attachmentFile}>{busy ? '正在保存…' : record.attachmentName ? '保存替换附件' : '保存附件'}</button>
      </div>
    </form>
    {error && <p role="alert" className="error-message">{error}</p>}
    {preview && <Suspense fallback={<p role="status">正在加载合同预览…</p>}>
      {/\.pdf$/i.test(record.attachmentName ?? '') && <ContractPdfPreview key={record.id + ':' + record.version} path={crmPath(path)} />}
      {/\.docx?$/i.test(record.attachmentName ?? '') && <ContractWordPreview key={record.id + ':' + record.version} path={crmPath(path)} name={record.attachmentName!} />}
    </Suspense>}
  </section>
}
