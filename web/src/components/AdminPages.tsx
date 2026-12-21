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
import { currentOrganizationMembers } from '../data/organizationHierarchy.ts'
import { Icon } from './Icon.tsx'
import { Select } from './Select.tsx'
import { PersonnelTable } from './PersonnelTable.tsx'
import { RestoreAccountDialog } from './RestoreAccountDialog.tsx'
import { displayedPersonnelRoles, canRestoreAccount, organizationCounts } from '../data/personnelDisplay.ts'
import { ContractsPage } from './crm/ContractsPage.tsx'
import { CrmDialog } from './crm/shared.tsx'
import { OrganizationTree } from './OrganizationTree.tsx'
import './adminDirectory.css'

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
  const eligible = data.people.filter(person => {
    const roles = displayedPersonnelRoles(person)
    const searchable = [person.displayName, person.loginName, ...roles.map(role => roleLabels[role])].join(' ').toLowerCase()
    return (!employment || (person.employmentStatus ?? 'IN_SERVICE') === employment)
      && (!term || searchable.includes(term)) && (!roleFilter || roles.includes(roleFilter as Role))
  })
  const unassigned = eligible.filter(person => !data.units.some(unit => unit.id === person.orgUnitId))
  const matches = unitFilter === 'unassigned' ? unassigned : eligible.filter(person => belongsToOrganization(data, person, unitFilter))
  const activeDetail = detail && (data.people.find(person => person.id === detail.id) ?? detail)
  const selectedName = unitFilter === 'unassigned' ? '未分配组织' : data.units.find(unit => unit.id === unitFilter)?.name ?? '全部人员'
  const hasFilters = !!(term || unitFilter || roleFilter || employment !== 'IN_SERVICE')
  function resetFilters() { setQuery(''); setUnitFilter(''); setRoleFilter(''); setEmployment('IN_SERVICE') }
  function startAction(person: Person, action: 'job' | 'departure') {
    const handover = managerRole(person) && (action === 'job' || !!departureBlocker(data, person))
    setLifecycle(handover ? { person, action: 'replacement', continuation: action } : { person, action })
  }
  function fromDetail(action: () => void) {
    setDetail(null)
    action()
  }

  function detailActions(person: Person) {
    const departed = person.employmentStatus === 'DEPARTED'
    const self = person.id === data.currentUserId
    const admin = person.roles.includes('ADMIN')
    return <>
      <button className="button secondary" onClick={() => fromDetail(() => setContractPerson(person))}>查看合同</button>
      {!admin && <button className="button secondary" disabled={departed || self}
        onClick={() => fromDetail(() => startAction(person, 'job'))}>岗位调整</button>}
      {!departed && !self && <button className="button secondary"
        onClick={() => fromDetail(() => startAction(person, 'departure'))}>办理离职</button>}
      {!departed && !self && person.status !== 'DISABLED' && managerRole(person) && <button className="button secondary"
        onClick={() => fromDetail(() => setLifecycle({ person, action: 'replacement' }))}>更换负责人</button>}
      <button className="button secondary" onClick={() => fromDetail(() => setLifecycle({ person, action: 'history' }))}>变动记录</button>
      {departed && <button className="button secondary" onClick={() => fromDetail(() => setRestore(person))}>撤销离职</button>}
      {canRestoreAccount(person) && <button className="button secondary" onClick={() => fromDetail(() => setRestore(person))}>恢复账号</button>}
    </>
  }

  return <section className="panel admin-directory" aria-label="人员与角色">
    <header className="panel-heading">
      <h2>企业人员</h2>
      <div className="personnel-toolbar">
        <button className="button secondary" onClick={() => onCredentialTool('export')}>批量交付</button>
        <button className="button secondary" onClick={() => onCredentialTool('bulk')}>批量创建</button>
        <button className="button primary" onClick={() => onEdit({ kind: 'person' })}><Icon name="plus" size={18} />新增人员</button>
      </div>
    </header>
    <div className="directory-columns">
      <nav className="directory-sidebar" aria-label="按组织筛选">
        <header className="directory-sidebar-heading"><h3>组织架构</h3></header>
        <button className="directory-tree-choice directory-scope" aria-pressed={!unitFilter} onClick={() => setUnitFilter('')}>
          <Icon name="people" size={16} /><span className="directory-node-name">全部人员</span><span className="directory-node-count">{eligible.length}</span>
        </button>
        <OrganizationTree units={data.units} selection={unitFilter} onSelect={setUnitFilter}
          count={id => eligible.filter(person => belongsToOrganization(data, person, id)).length} />
        {(unassigned.length > 0 || unitFilter === 'unassigned') && <button className="directory-tree-choice directory-scope"
          aria-pressed={unitFilter === 'unassigned'} onClick={() => setUnitFilter('unassigned')}>
          <span className="directory-node-name">未分配组织</span><span className="directory-node-count">{unassigned.length}</span>
        </button>}
      </nav>
      <section className="directory-main" aria-labelledby="personnel-results">
        <div className="directory-title">
          <h3 id="personnel-results">{selectedName}</h3><span role="status">{matches.length} 人</span>
        </div>
        <div className="directory-filters">
          <Search value={query} onChange={setQuery} placeholder="搜索姓名、登录名或角色" />
          <Select label="按角色筛选" value={roleFilter} onChange={setRoleFilter}
            options={[{ value: '', label: '全部角色' }, ...(Object.keys(roleLabels) as Role[]).map(role => ({ value: role, label: roleLabels[role] }))]} />
          <Select label="在职状态" value={employment} onChange={setEmployment}
            options={[{ value: 'IN_SERVICE', label: '在职人员' }, { value: 'DEPARTED', label: '已离职人员' }, { value: '', label: '全部人员' }]} />
          {hasFilters && <button className="text-button" onClick={resetFilters}>重置筛选</button>}
        </div>
        {restoredName && <p role="status">已撤销 {restoredName} 的离职。</p>}
        {matches.length ? <PersonnelTable key={[query, unitFilter, roleFilter, employment].join('|')}
          people={matches} data={data} onDetail={setDetail} /> : <div className="empty-state">
          <h3>没有符合条件的人员</h3>
        </div>}
      </section>
    </div>
    {lifecycle && <PersonnelLifecycleDialog key={lifecycle.person.id + lifecycle.action} person={data.people.find(p => p.id === lifecycle.person.id) ?? lifecycle.person} action={lifecycle.action} continuation={lifecycle.continuation} data={data} onClose={() => setLifecycle(null)} onSaved={next => { onUpdated(next); const person = next.people.find(value => value.id === lifecycle.person.id); setLifecycle(lifecycle.continuation && person ? { person, action: lifecycle.continuation } : null) }} />}
    {restore && <RestoreAccountDialog data={data} person={data.people.find(value => value.id === restore.id) ?? restore} onClose={() => setRestore(null)} onSaved={next => {
      onUpdated(next)
      if (restore.employmentStatus === 'DEPARTED') setRestoredName(restore.displayName)
      setRestore(null)
    }} />}
    {contractPerson && <CrmDialog title={contractPerson.displayName + '的合同'} wide onClose={() => setContractPerson(null)}>
      <ContractsPage employeeId={contractPerson.id} people={[contractPerson]} units={data.units} refresh={data} />
    </CrmDialog>}
    {activeDetail && <PersonDetails person={activeDetail} data={data} onClose={() => setDetail(null)}
      onEdit={() => fromDetail(() => onEdit({ kind: 'person', item: activeDetail }))}
      onResetPassword={activeDetail.employmentStatus !== 'DEPARTED' && !activeDetail.roles.includes('ADMIN')
        ? () => fromDetail(() => onResetPassword(activeDetail)) : undefined}
      actions={detailActions(activeDetail)} />}
  </section>
}

export function OrganizationPage({ data, onEdit, selectedId, onSelect, onDelete }: PageProps & {
  selectedId: string
  onSelect: (id: string) => void
  onDelete: (unit: OrgUnit) => void
}) {
  const [detail, setDetail] = useState<Person | null>(null)
  const selected = data.units.find(unit => unit.id === selectedId) ?? data.units.find(unit => unit.kind === 'COMPANY') ?? data.units[0]
  if (!selected) return <p className="empty-state">暂无组织。</p>
  const blocker = organizationDeletionBlocker(data, selected.id)
  const parent = data.units.find(unit => unit.id === selected.parentId)
  const members = currentOrganizationMembers(data.people, selected.id)
  const children = data.units.filter(unit => unit.parentId === selected.id)
  return <section className="panel admin-directory" aria-label="组织管理">
    <header className="panel-heading">
      <h2>{data.enterprise.name}</h2>
      <button className="button secondary" onClick={() => onEdit({ kind: 'enterprise', item: data.enterprise })}>编辑公司信息</button>
    </header>
    <div className="directory-columns">
      <nav className="directory-sidebar" aria-label="组织架构">
        <header className="directory-sidebar-heading">
          <h3>组织架构</h3>
          <button className="icon-button bordered" aria-label="新增组织"
            onClick={() => onEdit({ kind: 'unit', parentId: selected.kind === 'TEAM' ? selected.parentId ?? undefined : selected.id })}>
            <Icon name="plus" size={19} />
          </button>
        </header>
        <OrganizationTree units={data.units} selection={selected.id} onSelect={onSelect}
          count={id => organizationCounts(data, id).inclusive} />
      </nav>
      <section className="directory-main" aria-labelledby="selected-organization">
        <div className="directory-title directory-organization-heading">
          <div><span>{unitLabels[selected.kind]}</span><h3 id="selected-organization">{selected.name}</h3></div>
          <div className="organization-actions">
            {selected.kind !== 'TEAM' && <button className="button secondary" onClick={() => onEdit({ kind: 'unit', parentId: selected.id })}>
              <Icon name="plus" size={16} />{selected.kind === 'COMPANY' ? '新增部门' : '新增团队'}
            </button>}
            {selected.kind !== 'COMPANY' && <>
              <button className="button secondary" onClick={() => onEdit({ kind: 'unit', item: selected })}>编辑组织</button>
              <button className="button danger" disabled={!!blocker} title={blocker ?? undefined} onClick={() => onDelete(selected)}>删除组织</button>
            </>}
          </div>
        </div>
        {selected.kind !== 'COMPANY' && blocker && <p className="directory-note">{blocker}</p>}
        <dl className="directory-org-summary">
          <div><dt>上级组织</dt><dd>{parent?.name ?? '无上级（公司根组织）'}</dd></div>
          <div><dt>直属人数</dt><dd>{members.length} 人</dd></div>
          <div><dt>总人数</dt><dd>{organizationCounts(data, selected.id).inclusive} 人</dd></div>
          <div><dt>直属下级组织</dt><dd>{children.length} 个</dd></div>
        </dl>
        {children.length > 0 && <section className="directory-block" aria-label="直属下级组织">
          <h4>直属下级组织</h4>
          <ul className="directory-child-list">{children.map(unit => <li key={unit.id}>
            <button className="text-button" onClick={() => onSelect(unit.id)}>{unit.name}</button>
            <span>{unitLabels[unit.kind]}</span>
          </li>)}</ul>
        </section>}
        <section className="directory-block" aria-label="直属成员">
          <div className="directory-title"><h4>直属成员</h4>
            <button className="text-button" onClick={() => onEdit({ kind: 'person', orgUnitId: selected.id })}>
              <Icon name="plus" size={16} />新增人员
            </button>
          </div>
          {members.length ? <PersonnelTable key={selected.id} people={members} data={data} onDetail={setDetail} /> :
            <p className="directory-note">暂无直属成员</p>}
        </section>
      </section>
    </div>
    {detail && <PersonDetails person={detail} data={data} onClose={() => setDetail(null)}
      onEdit={() => { setDetail(null); onEdit({ kind: 'person', item: detail }) }} />}
  </section>
}
