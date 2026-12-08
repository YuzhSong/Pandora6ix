import { DateField } from './DateTimeField.tsx'
import { personnelHistoryFields, personnelHistoryValue } from '../data/personnelHistory.ts'
import { supervisorOptionLabel } from '../data/personnelDisplay.ts'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import type { AdminData, Person, PersonnelChange, Role } from '../data/types.ts'
import { departureBlocker, managerRole, replacementCandidates } from '../data/personnelResponsibility.ts'
import { roleLabels } from '../data/types.ts'
import { adminRepository } from '../data/repository.ts'
import { errorMessage } from '../api/feedback.ts'
import { ApiError } from '../api/client.ts'
import { organizationFilterOptions } from '../data/organizationHierarchy.ts'
import { canHaveSupervisor, organizationSupervisor, reportingError } from '../data/supervisors.ts'
import { businessRoles, organizationAllowsRole, validateRoleOrganization } from '../data/personnelCreation.ts'
import { Select } from './Select.tsx'
import { Icon } from './Icon.tsx'
import { ValidatedForm } from './ValidatedForm.tsx'

export type PersonnelAction = 'departure' | 'job' | 'history' | 'replacement'
export function PersonnelLifecycleDialog({ person, action, continuation, data, onClose, onSaved }: { person: Person; action: PersonnelAction; continuation?: 'job' | 'departure'; data: AdminData; onClose: () => void; onSaved: (data: AdminData) => void }) {
  const dialog = useRef<HTMLDialogElement>(null), submitting = useRef(false)
  const [org, setOrg] = useState(person.orgUnitId)
  const [jobRole, setJobRole] = useState<Role>(() => managerRole(person) ?? 'EMPLOYEE')
  const roles = [jobRole]
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: data.enterprise.businessTimezone || 'UTC', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date())
  const [date, setDate] = useState(today), [error, setError] = useState(''), [busy, setBusy] = useState(false), [blocked, setBlocked] = useState(false)
  const [history, setHistory] = useState<PersonnelChange[] | null>(null)
  const [successorId, setSuccessorId] = useState(''), [successorTitle] = useState<string>(roleLabels[managerRole(person) ?? 'EMPLOYEE']), [formerTitle] = useState('员工')
  const [formerTeam, setFormerTeam] = useState('')
  const successors = replacementCandidates(data, person), departureError = departureBlocker(data, person)
  const successor = successors.find(value => value.id === successorId)
  const organizations = organizationFilterOptions(data.units)
  const teams = organizations.filter(option => data.units.some(unit => unit.id === option.value && unit.kind === 'TEAM'))
  const formerOrgIsTeam = teams.some(option => option.value === person.orgUnitId)
  const replacementTeam = formerOrgIsTeam ? person.orgUnitId : formerTeam ||
    (teams.some(option => option.value === successor?.orgUnitId) ? successor?.orgUnitId : undefined)
  const reports = data.people.filter(value => value.supervisorId === person.id && value.employmentStatus !== 'DEPARTED')
  const supervisor = organizationSupervisor(data, org, roles, person.id)
  const effectiveSupervisor = supervisor?.id ?? ''
  const title = action === 'departure' ? '办理离职' : action === 'job' ? '岗位调整' : action === 'replacement' ? '更换负责人' : '人员变动记录'
  useEffect(() => { const opener = document.activeElement as HTMLElement | null, element = dialog.current; element?.showModal(); return () => { element?.close(); opener?.focus() } }, [])
  useEffect(() => {
    if (action !== 'history') return
    let active = true
    void adminRepository.personnelChanges(person.id).then(items => { if (active) setHistory(items) }).catch(reason => { if (active) setError(errorMessage(reason)) })
    return () => { active = false }
  }, [action, person.id])
  async function submit(event: FormEvent) {
    event.preventDefault(); if (submitting.current || blocked) return
    setError('')
    if (action === 'job') {
      if (person.roles.includes('ADMIN')) { setError('系统管理员不适用岗位调整。'); return }
      const invalid = reportingError(data.people.filter(p => p.employmentStatus !== 'DEPARTED'), person.id, roles, effectiveSupervisor)
      if (invalid) { setError(invalid); return }
      try { validateRoleOrganization(data, jobRole, org) }
      catch (reason) { setError(errorMessage(reason)); return }
    }
    if (action === 'replacement' && (!successor || !replacementTeam)) { setError(successor ? '请选择原负责人的所属团队。' : '请选择接任负责人。'); return }
    submitting.current = true; setBusy(true)
    try {
      const next = action === 'replacement' ? await adminRepository.replaceManager(person.id, successorId, person.version, successor!.version, successorTitle, formerTitle, replacementTeam) : action === 'departure' ? await adminRepository.departPerson(person.id, date, person.version) : await adminRepository.changePersonJob(person.id, { jobTitle: roles.length === person.roles.length && roles.every(role => person.roles.includes(role)) ? person.jobTitle : roles.filter(role => role !== 'ADMIN').map(role => roleLabels[role]).join('、'), orgUnitId: org, supervisorId: effectiveSupervisor || null, roles }, person.version)
      onSaved(next)
    } catch (reason) {
      setError(errorMessage(reason))
      if (!(reason instanceof ApiError) || ![400, 422].includes(reason.status)) setBlocked(true)
    } finally { submitting.current = false; setBusy(false) }
  }
  const showValue = (key: string, _value: unknown, snapshot: Record<string, unknown> = {}) => personnelHistoryValue(data, key, snapshot)
  const fieldLabels = personnelHistoryFields
  const orderedHistory = [...(history ?? [])].sort((a, b) => Date.parse(a.recordedAt) - Date.parse(b.recordedAt))
  let jobChangeNumber = 0
  return <dialog ref={dialog} className={`editor-dialog credential-tools-dialog${action === 'history' ? ' personnel-history-dialog' : ''}`} aria-label={title} onCancel={event => { event.preventDefault(); if (!busy) onClose() }}>
    <div className="dialog-head"><h2>{title} · {person.displayName}</h2><button className="icon-button" disabled={busy} onClick={onClose} aria-label={'关闭' + title}><Icon name="close" /></button></div>
    <ValidatedForm onSubmit={event => void submit(event)}>
      <div className="dialog-body">
        {action === 'replacement' && continuation && <div className="handover-guidance"><strong>第 1 步：交接负责人 → 第 2 步：{continuation === 'departure' ? '办理离职' : '岗位调整'}</strong><p>请先选择接任负责人。交接成功后，将继续为 {person.displayName} {continuation === 'departure' ? '办理离职' : '调整岗位'}。</p></div>}
        {action === 'replacement' && !successors.length && <p className="error-message" role="alert">暂无符合条件的接任人员，请先新增员工或调整人员岗位。</p>}
        {action === 'departure' && <><label>离职日期<DateField label="离职日期" value={date} max={today} required disabled={busy || blocked} onChange={setDate} /></label>{departureError && <p className="error-message" role="alert">{departureError}</p>}</>}
        {action === 'replacement' && <fieldset disabled={busy || blocked}><label>接任负责人<Select fitOptions label="接任负责人" popupMinWidth={420} value={successorId} options={[{ value: '', label: '请选择' }, ...successors.map(p => ({ value: p.id, label: supervisorOptionLabel(data, p) }))]} onChange={setSuccessorId} required /></label>{!formerOrgIsTeam && <label>原负责人所属团队<Select label="原负责人所属团队" required value={replacementTeam ?? ''} options={teams} onChange={setFormerTeam} /></label>}<dl className="info-list"><div><dt>负责组织</dt><dd>{data.units.find(unit => unit.id === person.orgUnitId)?.name ?? '未分配'}</dd></div><div><dt>接任角色</dt><dd>{roleLabels[managerRole(person) ?? 'EMPLOYEE']}</dd></div><div><dt>原负责人角色</dt><dd>{person.roles.includes('ADMIN') ? '系统管理员、普通员工' : '普通员工'}</dd></div><div><dt>调整直属下属</dt><dd>{reports.filter(p => p.id !== successorId).map(p => p.displayName).join('、') || '无'}</dd></div></dl></fieldset>}
        {action === 'job' && <fieldset disabled={busy || blocked}><label>所属组织<Select label="调整所属组织" value={org} options={organizations.filter(option => organizationAllowsRole(jobRole, data.units.find(unit => unit.id === option.value)?.kind))} onChange={setOrg} /></label><div className="lifecycle-roles" role="radiogroup" aria-label="岗位角色">{businessRoles.map(role => <label key={role}><input type="radio" name="job-role" checked={jobRole === role} onChange={() => setJobRole(role)} /><span>{roleLabels[role]}</span></label>)}</div>{canHaveSupervisor(roles) && <label>直属上级<input readOnly value={supervisor ? supervisorOptionLabel(data, supervisor) : '未设置'} /></label>}</fieldset>}
        {action === 'history' && <>{!history && !error && <p role="status">正在加载…</p>}{history?.length === 0 && <p className="quiet-empty">暂无变动记录</p>}<ol className="personnel-timeline">{orderedHistory.map((change, index) => <li className="personnel-change" key={change.id}>
          <span className="personnel-event-number">{index + 1}</span>
          <h3>{change.kind === 'DEPARTURE' ? '办理离职' : `第 ${++jobChangeNumber} 次岗位调整`}</h3>
          {change.kind === 'JOB_CHANGE' && change.beforeValues.orgUnitId !== change.afterValues.orgUnitId && <p className="personnel-transfer-summary">{showValue('orgUnitId', change.beforeValues.orgUnitId, change.beforeValues)} <span aria-label="调至">→</span> {showValue('orgUnitId', change.afterValues.orgUnitId, change.afterValues)}</p>}
          <p className="personnel-event-meta">操作人：{change.actorName ?? change.actorLoginName ?? '当时未保存操作人姓名'} · {new Date(change.recordedAt).toLocaleString('zh-CN')} · 生效日期：{change.effectiveDate}</p>
          <table className="personnel-change-table"><thead><tr><th scope="col">变动项目</th><th scope="col">{change.kind === 'DEPARTURE' ? '离职前' : '调整前'}</th><th scope="col">{change.kind === 'DEPARTURE' ? '离职后' : '调整后'}</th></tr></thead><tbody>{Object.entries(fieldLabels).map(([key, label]) => <tr key={key}><th scope="row">{label}</th><td>{showValue(key, change.beforeValues[key], change.beforeValues)}</td><td>{showValue(key, change.afterValues[key], change.afterValues)}</td></tr>)}</tbody></table>
        </li>)}</ol></>}
        {error && <p className="error-message" role="alert">{error}{blocked ? ' 请关闭并刷新资料后核对。' : ''}</p>}
      </div>
      <div className="dialog-footer"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>关闭</button>{action !== 'history' && <button className={`button ${action === 'departure' ? 'danger' : 'primary'}`} type="submit" disabled={busy || blocked || (action === 'departure' && !!departureError)}>{busy ? '正在保存…' : action === 'departure' ? '确认离职并停用账号' : action === 'replacement' ? continuation ? '确认交接并继续' : '确认更换负责人' : '保存岗位调整'}</button>}</div>
    </ValidatedForm>
  </dialog>
}
