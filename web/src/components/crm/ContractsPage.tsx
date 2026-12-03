import { lazy, Suspense, useDeferredValue, useMemo, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { apiClient } from '../../api/config.ts'
import { ApiError } from '../../api/client.ts'
import { errorMessage } from '../../api/feedback.ts'
import { DatePicker } from '../DateRangePicker.tsx'
import { DepartmentGroup } from '../DepartmentGroup.tsx'
import { Select } from '../Select.tsx'
import type { OrgUnit, Person } from '../../data/types.ts'
import { crmPath, useCrmQuery } from './api.ts'
import type { Labels, Row } from './api.ts'
import { CrmDialog, Detail, Pagination, RecordForm, RecordTable, RequestState } from './shared.tsx'
import './crm.css'

const ContractPdfPreview = lazy(() => import('./ContractPdfPreview.tsx'))
const maxPdfBytes = 10 * 1024 * 1024

type Contract = Row & {
  employeeUserId: string; employeeName: string; title: string; startDate: string; endDate: string;
  expiry: string; notes: string | null; attachmentName: string | null; departmentId?: string | null; departmentName?: string | null;
}
const expiries: Labels = { EXPIRING: '30 天内到期', EXPIRED: '已到期', ACTIVE: '有效', UPCOMING: '未开始' }
type ContractEmployee = Pick<Person, 'id' | 'displayName' | 'loginName'>
const columns = [
  { label: '合同', value: (row: Contract) => row.title },
  { label: '签约员工', value: (row: Contract) => row.employeeName },
  { label: '归属部门', value: (row: Contract) => row.departmentName || '未分配部门' },
  { label: '开始日期', value: (row: Contract) => row.startDate },
  { label: '到期日期', value: (row: Contract) => row.endDate },
  { label: '状态', value: (row: Contract) => <strong className={row.expiry === 'EXPIRED' || row.expiry === 'EXPIRING' ? 'crm-warning' : undefined}>{expiries[row.expiry]}</strong> },
  { label: '附件', value: (row: Contract) => row.attachmentName ? '已归档' : '未上传' },
]

function selectedPdf(form: FormData, required = false) {
  const file = form.get('file')
  if (!(file instanceof File) || !file.name) {
    if (required) throw new Error('请先选择要保存的 PDF。')
    return null
  }
  if (!file.size || file.size > maxPdfBytes || !/\.pdf$/i.test(file.name)) throw new Error('请选择有效的 PDF 文件，附件不能超过 10 MiB。')
  return file
}

function contractError(cause: unknown) {
  if (cause instanceof ApiError && cause.status === 413) return '文件超过当前服务允许的上传大小，请压缩 PDF 后重试。'
  return errorMessage(cause)
}

async function saveContract(form: FormData, record?: Contract) {
  const file = record ? null : selectedPdf(form)
  form.delete('file')
  const fields = Object.fromEntries(form)
  if (!fields.employeeUserId) throw new Error('请选择签约员工。')
  if (!fields.startDate || !fields.endDate) throw new Error('请选择合同开始日期和到期日期。')
  if (String(fields.endDate) < String(fields.startDate)) throw new Error('到期日期不能早于开始日期。')
  try {
    if (record) return await apiClient.request<Contract>(crmPath('contracts/' + record.id), { method: 'PUT', body: { ...fields, version: record.version } })
    if (!file) return await apiClient.request<Contract>(crmPath('contracts'), { method: 'POST', body: fields })
    const body = new FormData()
    body.append('contract', new Blob([JSON.stringify(fields)], { type: 'application/json' }))
    body.append('file', file)
    const saved = await apiClient.request<Contract>(crmPath('contracts/with-attachment'), { method: 'POST', body })
    if (!saved?.attachmentName) throw new ApiError('附件保存结果无法确认。', 201, 'INVALID_RESPONSE')
    return saved
  } catch (cause) {
    if (cause instanceof ApiError && (cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')) {
      throw new Error('无法确认保存结果，请先在劳动合同列表核对后再提交。')
    }
    throw new Error(contractError(cause))
  }
}

export function ContractsPage({ people, refresh, units }: { people: ContractEmployee[]; refresh: unknown; units: OrgUnit[] }) {
  const [search, setSearch] = useState('')
  const [expiry, setExpiry] = useState('')
  const [view, setView] = useState<'list' | 'department'>('list')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState(false)
  const [savedRecord, setSavedRecord] = useState<Contract | null>(null)
  const [notice, setNotice] = useState('')
  const key = useMemo(() => ({ refresh, revision }), [refresh, revision])
  const query = useDeferredValue(search)
  const filterKey = JSON.stringify([query, expiry])
  const departments = units.filter(unit => unit.kind === 'DEPARTMENT').sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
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

  return <section className="panel crm-panel" aria-label="劳动合同档案">
    <div className="crm-toolbar">
      <label>搜索员工<input type="search" maxLength={128} value={search} onChange={event => setSearch(event.target.value)} /></label>
      <label className="contract-expiry-filter">到期状态<Select label="到期状态" value={expiry} options={[
        { value: '', label: '全部' }, ...Object.entries(expiries).map(([value, label]) => ({ value, label })),
      ]} onChange={setExpiry} /></label>
      <div className="crm-view-switch" role="group" aria-label="劳动合同视图">
        <button type="button" className="button secondary" aria-pressed={view === 'list'} onClick={() => setView('list')}>列表</button>
        <button type="button" className="button secondary" aria-pressed={view === 'department'} onClick={() => setView('department')}>按部门</button>
      </div>
      <button className="button primary crm-new" onClick={() => setAdding(true)}>新增合同</button>
    </div>
    {view === 'list' ? <ContractList key={filterKey} query={query} expiry={expiry} refresh={key} onOpen={openContract} /> :
      <div className="contract-department-groups">
        {[...departments, { id: 'unassigned', name: '未分配部门' }].map(unit => <DepartmentGroup key={unit.id} name={unit.name}>
          <ContractList key={filterKey} query={query} expiry={expiry} refresh={key} departmentId={unit.id} onOpen={openContract} />
        </DepartmentGroup>)}
      </div>}
    {selected && <CrmDialog title="劳动合同详情" wide onClose={() => openContract(null)}
      headerAction={record && !editing && <button className="button secondary" type="button" onClick={() => { setNotice(''); setEditing(true) }}>编辑合同</button>}>
      <RequestState loading={!record} error={detail.error} />
      {record && <div className="contract-detail-layout">
        <div className="contract-detail-metadata">
          {editing ? <RecordForm<Contract> path="contracts" title="编辑劳动合同" inline onClose={() => setEditing(false)}
            save={form => saveContract(form, record)} onSaved={saved => {
              setEditing(false)
              updateContract(saved, '合同信息已保存。')
            }}>
            <ContractFields people={people} record={record} />
          </RecordForm> : <Detail values={[[ '合同', record.title ], [ '签约员工', record.employeeName ], [ '归属部门', record.departmentName || '未分配部门' ],
            [ '开始日期', record.startDate ], [ '到期日期', record.endDate ],
            [ '到期状态', expiries[record.expiry] ], [ '备注', record.notes ]]} />}
          {notice && <p role="status">{notice}</p>}
        </div>
        <Attachment key={record.id} record={record} onRefresh={message => {
          setSavedRecord(null)
          setNotice(message)
          setRevision(previous => previous + 1)
        }} />
      </div>}
    </CrmDialog>}
    {adding && <RecordForm<Contract> path="contracts" title="新增劳动合同" dialogClassName="contract-create-dialog"
      onClose={() => setAdding(false)} onSaved={saved => {
        setAdding(false)
        setSelected(saved.id)
        updateContract(saved, saved.attachmentName ? '合同已保存，PDF 已归档。' : '合同已保存。')
      }}
      save={form => saveContract(form)}>
      <ContractFields people={people} />
    </RecordForm>}
  </section>
}

function ContractList({ query, expiry, departmentId = '', refresh, onOpen }: {
  query: string; expiry: string; departmentId?: string; refresh: unknown; onOpen: (id: string) => void
}) {
  const [offset, setOffset] = useState(0)
  const result = useCrmQuery<Contract[]>(crmPath('contracts', { q: query, expiry, offset, departmentId }), refresh)
  const expectedDepartment = departmentId === 'unassigned' ? null : departmentId
  if (departmentId && result.data?.some(row => row.departmentId !== expectedDepartment)) {
    return <RequestState loading={false} error="未能核对合同的部门，请确认后端已更新后再试。" />
  }
  return <div className="contract-list-results">
    <RequestState loading={!result.data} error={result.error} />
    {result.data && <RecordTable columns={departmentId ? columns.filter(column => column.label !== '归属部门') : columns} rows={result.data} onOpen={onOpen} />}
    <Pagination offset={offset} onChange={setOffset} count={result.data?.length} />
  </div>
}

function ContractFields({ people, record }: { people: ContractEmployee[]; record?: Contract }) {
  const [employee, setEmployee] = useState(record?.employeeUserId ?? '')
  const [start, setStart] = useState(record?.startDate ?? '')
  const [end, setEnd] = useState(record?.endDate ?? '')
  const employeeOptions = people.map(person => ({ value: person.id, label: `${person.displayName}（${person.loginName}）` }))
  if (record && !employeeOptions.some(option => option.value === record.employeeUserId)) {
    employeeOptions.unshift({ value: record.employeeUserId, label: record.employeeName })
  }
  return <>
    <label>合同名称<input name="title" required maxLength={128} defaultValue={record?.title} autoFocus={!!record} /></label>
    <input type="hidden" name="employeeUserId" value={employee} />
    <input type="hidden" name="startDate" value={start} />
    <input type="hidden" name="endDate" value={end} />
    <label>签约员工<Select label="签约员工" required value={employee} onChange={setEmployee}
      options={[{ value: '', label: '请选择签约员工' }, ...employeeOptions]} />
      {record && employee && employee !== record.employeeUserId && <small>保存后，合同及附件将关联至所选员工，由该员工本人查看。</small>}
    </label>
    <label>开始日期<DatePicker label="开始日期" value={start} onChange={setStart} /></label>
    <label>到期日期<DatePicker label="到期日期" value={end} onChange={setEnd} /></label>
    <label className="crm-wide">备注<textarea name="notes" maxLength={2000} defaultValue={record?.notes || ''} /></label>
    {!record && <div className="crm-wide"><ContractFilePicker /></div>}
  </>
}

function ContractFilePicker({ disabled = false }: { disabled?: boolean }) {
  const input = useRef<HTMLInputElement>(null)
  const [name, setName] = useState('')
  return <div className="contract-file-picker">
    <span>PDF 附件（最多 10 MiB）</span>
    <div className="contract-file-actions">
      <input ref={input} name="file" type="file" accept="application/pdf,.pdf" hidden disabled={disabled}
        onChange={event => setName(event.currentTarget.files?.[0]?.name ?? '')} />
      <button className="button secondary" type="button" disabled={disabled} onClick={() => input.current?.click()}>选择 PDF</button>
      {name && <><span>{name}</span><button className="text-button" type="button" disabled={disabled} onClick={() => {
        if (input.current) input.current.value = ''
        setName('')
      }}>取消选择</button></>}
    </div>
  </div>
}

function Attachment({ record, onRefresh }: { record: Contract; onRefresh: (message: string) => void }) {
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [preview, setPreview] = useState(false)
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
      selectedPdf(form, true)
      const saved = await apiClient.request<Contract>(crmPath(path, { version: record.version }), { method: 'PUT', body: form })
      if (saved?.id !== record.id || !saved.attachmentName || saved.version !== record.version + 1) {
        throw new ApiError('附件保存结果无法确认。', 200, 'INVALID_RESPONSE')
      }
      onRefresh('PDF 已保存。')
    } catch (cause) {
      if (cause instanceof ApiError && (cause.code === 'VERSION_CONFLICT' || cause.code === 'INVALID_RESPONSE' || cause.status === 0 || cause.status >= 500)) {
        onRefresh('请核对下面显示的附件；如果尚未保存，请重新选择 PDF。')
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
  return <section className="crm-subsection contract-detail-attachment" aria-label="合同附件" tabIndex={0}>
    <h3>合同附件</h3>
    {record.attachmentName ?
      <div className="contract-file-actions contract-attachment-actions">
        <span>{record.attachmentName}</span>
        <button className="button secondary" type="button" aria-expanded={preview} disabled={busy} onClick={() => setPreview(open => !open)}>{preview ? '收起预览' : '预览 PDF'}</button>
        <button className="button secondary" type="button" disabled={busy} onClick={() => void download()}>下载 PDF</button>
      </div>
      : <p>尚未上传附件。</p>}
    <form className="crm-toolbar" onSubmit={event => void upload(event)}>
      <ContractFilePicker disabled={busy} />
      <button className="button primary" disabled={busy}>{busy ? '正在保存…' : record.attachmentName ? '保存替换附件' : '保存附件'}</button>
    </form>
    {error && <p role="alert" className="error-message">{error}</p>}
    {preview && <Suspense fallback={<p role="status">正在加载 PDF 预览…</p>}><ContractPdfPreview path={crmPath(path)} /></Suspense>}
  </section>
}
