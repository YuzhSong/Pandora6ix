import { departureBlocker, managerRole } from '../data/personnelResponsibility.ts'
import { PersonnelLifecycleDialog } from './PersonnelLifecycleDialog.tsx'
import type { PersonnelAction } from './PersonnelLifecycleDialog.tsx'
import { useState } from 'react'
import type { AdminData, OrgUnit, Role } from '../data/types.ts'
import { roleLabels, unitLabels } from '../data/types.ts'
import type { EditRequest } from './AdminEditor.tsx'
import { PersonDetails } from './PersonDetails.tsx'
import type { Person } from '../data/types.ts'
import { belongsToOrganization } from '../data/personnelGroups.ts'
import { organizationDeletionBlocker } from '../data/organizationEditing.ts'
import { currentOrganizationMembers, organizationFilterOptions } from '../data/organizationHierarchy.ts'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'
import { PersonnelTable } from './PersonnelTable.tsx'
import { RestoreAccountDialog } from './RestoreAccountDialog.tsx'
import { displayedPersonnelRoles, canRestoreAccount, organizationCounts } from '../data/personnelDisplay.ts'
import { ContractsPage } from './crm/ContractsPage.tsx'
import { CrmDialog } from './crm/shared.tsx'
import { PersonStatusBadge } from './PersonStatusBadge.tsx'

interface PageProps { data: AdminData; onEdit: (request: EditRequest) => void }

function Search({ value, onChange, placeholder }: { value: string; onChange: (value: string) => void; placeholder: string }) {
  return <label className="search-box"><Icon name="search" size={18} /><input aria-label={placeholder} placeholder={placeholder} value={value} onChange={event => onChange(event.target.value)} />{value && <button className="icon-button" aria-label="清空搜索" onClick={() => onChange('')}><Icon name="close" size={15} /></button>}</label>
}

export function PeoplePage({ data, onEdit, onCredentialTool, onResetPassword, onUpdated }: PageProps & { onUpdated: (data: AdminData) => void; onCredentialTool: (tool: 'bulk' | 'export') => void; onResetPassword: (person: Person) => void }) {
  const [lifecycle, setLifecycle] = useState<{ person: Person; action: PersonnelAction; continuation?: 'job' | 'departure' } | null>(null)
  const [employment, setEmployment] = useState('IN_SERVICE')
  const [restore, setRestore] = useState<Person | null>(null)
  const [restoredName, setRestoredName] = useState('')
  const [query, setQuery] = useState('')
  const [unitFilter, setUnitFilter] = useState('')
  const [roleFilter, setRoleFilter] = useState('')
  const [detail, setDetail] = useState<Person | null>(null)
  const [contractPerson, setContractPerson] = useState<Person | null>(null)
  const term = query.trim().toLowerCase()
  const matches = data.people.filter(person => {
    return (employment === '' || (person.employmentStatus ?? 'IN_SERVICE') === employment) && (!term || (person.displayName + ' ' + person.loginName + ' ' + displayedPersonnelRoles(person).map(role => roleLabels[role]).join(' ')).toLowerCase().includes(term)) && belongsToOrganization(data, person, unitFilter) && (!roleFilter || displayedPersonnelRoles(person).includes(roleFilter as Role))
  })
  const filtered = !!(term || unitFilter || roleFilter)
  const hasFilters = filtered || employment !== ''
  function resetFilters() { setQuery(''); setUnitFilter(''); setRoleFilter(''); setEmployment('') }
  function startAction(person: Person, action: 'job' | 'departure') {
    const handover = managerRole(person) && (action === 'job' || !!departureBlocker(data, person))
    setLifecycle(handover ? { person, action: 'replacement', continuation: action } : { person, action })
  }
  const selectedPerson = detail ? data.people.find(person => person.id === detail.id) ?? detail : null
  function personActions(person: Person) {
    const active = person.employmentStatus !== 'DEPARTED'
    const managesPeople = !person.roles.includes('ADMIN') && person.id !== data.currentUserId
    function open(action: () => void) { setDetail(null); action() }
    return <>
      <button className="button secondary" onClick={() => open(() => setContractPerson(person))}>查看合同</button>
      {active && managesPeople && <button className="button secondary" onClick={() => open(() => startAction(person, 'job'))}>岗位调整</button>}
      {active && person.id !== data.currentUserId && <button className="button secondary" onClick={() => open(() => startAction(person, 'departure'))}>办理离职</button>}
      {active && person.status !== 'DISABLED' && person.id !== data.currentUserId && managerRole(person) &&
        <button className="button secondary" onClick={() => open(() => setLifecycle({ person, action: 'replacement' }))}>更换负责人</button>}
      <button className="button secondary" onClick={() => open(() => setLifecycle({ person, action: 'history' }))}>变动记录</button>
      {!active && <button className="button secondary" onClick={() => open(() => setRestore(person))}>撤销离职</button>}
      {canRestoreAccount(person) && <button className="button secondary" onClick={() => open(() => setRestore(person))}>恢复账号</button>}
    </>
  }
  return <section className="panel personnel-directory" aria-label="人员与角色">
    <div className="panel-heading"><h2>企业人员</h2><div className="personnel-toolbar"><button className="button secondary" onClick={() => onCredentialTool('export')}>批量交付</button><button className="button secondary" onClick={() => onCredentialTool('bulk')}>批量创建</button><button className="button primary" onClick={() => onEdit({ kind: 'person' })}><Icon name="plus" size={18} />新增人员</button></div></div>
    <div className="filters"><Search value={query} onChange={setQuery} placeholder="搜索姓名、登录名或角色" /><Select className="organization-filter" label="按组织筛选" value={unitFilter} onChange={setUnitFilter} options={[{ value: '', label: '全部组织' }, ...organizationFilterOptions(data.units)]} /><Select label="按角色筛选" value={roleFilter} onChange={setRoleFilter} options={[{ value: '', label: '全部角色' }, ...(Object.keys(roleLabels) as Role[]).map(role => ({ value: role, label: roleLabels[role] }))]} /><Select label="在职状态" value={employment} onChange={setEmployment} options={[{ value: 'IN_SERVICE', label: '在职人员' }, { value: 'DEPARTED', label: '已离职人员' }, { value: '', label: '全部人员' }]} />{hasFilters && <button className="text-button" onClick={resetFilters}>重置筛选</button>}</div>
    {restoredName && <p role="status" className="panel-note">已撤销 {restoredName} 的离职。</p>}
    <div className="personnel-result-count" role="status">当前 {matches.length} 人 / 全部 {data.people.length} 人</div>{matches.length > 0 && <PersonnelTable key={JSON.stringify([query, unitFilter, roleFilter, employment])} people={matches} data={data} onDetail={setDetail} />}
    {!matches.length && <div className="empty-state"><h3>没有符合条件的人员</h3><button className="button secondary" onClick={resetFilters}>重置筛选</button></div>}
    {lifecycle && <PersonnelLifecycleDialog key={lifecycle.person.id + lifecycle.action} person={data.people.find(p => p.id === lifecycle.person.id) ?? lifecycle.person} action={lifecycle.action} continuation={lifecycle.continuation} data={data} onClose={() => setLifecycle(null)} onSaved={next => { onUpdated(next); const person = next.people.find(value => value.id === lifecycle.person.id); setLifecycle(lifecycle.continuation && person ? { person, action: lifecycle.continuation } : null) }} />}
    {restore && <RestoreAccountDialog data={data} person={data.people.find(value => value.id === restore.id) ?? restore} onClose={() => setRestore(null)} onSaved={next => {
      onUpdated(next)
      if (restore.employmentStatus === 'DEPARTED') setRestoredName(restore.displayName)
      setRestore(null)
    }} />}
    {contractPerson && <CrmDialog title={contractPerson.displayName + '的合同'} wide onClose={() => setContractPerson(null)}>
      <ContractsPage employeeId={contractPerson.id} people={[contractPerson]} units={data.units} refresh={data} />
    </CrmDialog>}
    {selectedPerson && <PersonDetails person={selectedPerson} data={data} actions={personActions(selectedPerson)} onClose={() => setDetail(null)}
      onResetPassword={selectedPerson.employmentStatus !== 'DEPARTED' && !selectedPerson.roles.includes('ADMIN') ? () => { setDetail(null); onResetPassword(selectedPerson) } : undefined}
      onEdit={() => { setDetail(null); onEdit({ kind: 'person', item: selectedPerson }) }} />}
  </section>
}

export function OrganizationPage({ data, onEdit, selectedId, onSelect: setSelectedId, onDelete }: PageProps & { selectedId: string; onSelect: (id: string) => void; onDelete: (unit: OrgUnit) => void }) {
  const selected = data.units.find(unit => unit.id === selectedId) ?? data.units.find(unit => unit.kind === 'COMPANY') ?? data.units[0]
  const blocker = organizationDeletionBlocker(data, selected.id)
  const parent = data.units.find(unit => unit.id === selected.parentId)
  const members = currentOrganizationMembers(data.people, selected.id)
  const children = data.units.filter(unit => unit.parentId === selected.id)
  const directory = organizationFilterOptions(data.units)
  return <section className="panel organization-workspace" aria-label="组织目录">
    <div className="panel-heading"><div><h2>{data.enterprise.name}</h2><p>{data.units.length} 个组织</p></div>
      <button className="button secondary" onClick={() => onEdit({ kind: 'enterprise', item: data.enterprise })}>编辑公司信息</button></div>
    <div className="organization-grid">
      <section className="organization-directory">
        <div className="panel-heading"><h2>组织目录</h2><button className="icon-button bordered" aria-label="新增组织" onClick={() => onEdit({ kind: 'unit', parentId: selected.kind === 'TEAM' ? selected.parentId ?? undefined : selected.id })}><Icon name="plus" size={19} /></button></div>
        <ul>{directory.map(option => {
          const counts = organizationCounts(data, option.value)
          const parentPath = option.accessibleLabel.slice(0, -(option.label.length + 3))
          return <li key={option.value}><button type="button" aria-current={option.value === selected.id ? 'true' : undefined} onClick={() => setSelectedId(option.value)}>
            <span className="organization-directory-name"><strong>{option.label}</strong>{parentPath && <small>{parentPath}</small>}</span>
            <small>直属 {counts.direct} · 总计 {counts.inclusive}</small>
          </button></li>
        })}</ul>
      </section>
    <section className="organization-detail"><div className="panel-heading"><div className="organization-title"><span className="large-icon"><Icon name="organization" size={24} /></span><div><span className="eyebrow">{unitLabels[selected.kind]}</span><h2>{selected.name}</h2></div></div><div className="organization-actions">{selected.kind !== 'TEAM' && <button className="button secondary" onClick={() => onEdit({ kind: 'unit', parentId: selected.id })}><Icon name="plus" size={16} />{selected.kind === 'COMPANY' ? '新增部门' : '新增团队'}</button>}{selected.kind !== 'COMPANY' && <button className="button secondary" onClick={() => onEdit({ kind: 'unit', item: selected })}>编辑组织</button>}{selected.kind !== 'COMPANY' && <button className="button danger" disabled={!!blocker} title={blocker ?? undefined} onClick={() => onDelete(selected)}>删除组织</button>}</div></div>{selected.kind !== 'COMPANY' && blocker && <p className="organization-delete-note">{blocker}</p>}<dl className="detail-grid"><div><dt>上级组织</dt><dd>{parent?.name ?? '无上级（公司根组织）'}</dd></div><div><dt>直属人数</dt><dd>{members.length} 位</dd></div><div><dt>总人数</dt><dd>{organizationCounts(data, selected.id).inclusive} 位</dd></div><div><dt>直属下级组织</dt><dd>{children.length} 个</dd></div></dl><h3 className="section-label">直属下级组织</h3>{children.length ? <div className="child-units">{children.map(unit => <button key={unit.id} onClick={() => setSelectedId(unit.id)}><Icon name="organization" /><div><strong>{unit.name}</strong><span>{unitLabels[unit.kind]}</span></div><Icon name="chevron" size={17} /></button>)}</div> : <p className="quiet-empty">暂无直属下级组织</p>}<div className="members-heading"><h3 className="section-label">直属成员</h3><button className="text-button" onClick={() => onEdit({ kind: 'person', orgUnitId: selected.id })}><Icon name="plus" size={16} />新增人员</button></div>{members.length ? <div className="member-list">{members.map(person => <div key={person.id} className="person-summary"><span className="avatar">{person.displayName.slice(0, 1)}</span><div><div className="person-name-line"><strong>{person.displayName}</strong><PersonStatusBadge person={person} /></div><span>{displayedPersonnelRoles(person).map(role => roleLabels[role]).join("、")}</span></div><button className="text-button" onClick={() => onEdit({ kind: 'person', item: person })}>编辑</button></div>)}</div> : <p className="quiet-empty">暂无成员</p>}</section>
    </div>
  </section>
}
