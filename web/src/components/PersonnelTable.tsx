import { useState } from 'react'
import type { AdminData, Person } from '../data/types.ts'
import { displayedPersonnelRoles, organizationPath, sortPersonnel } from '../data/personnelDisplay.ts'
import { PersonStatusBadge } from './PersonStatusBadge.tsx'
import { RoleBadge } from './RoleBadge.tsx'

const pageSize = 20

export function PersonnelTable({ people, data, onDetail }: {
  people: Person[]
  data: AdminData
  onDetail: (person: Person) => void
}) {
  const [page, setPage] = useState(1)
  const pages = Math.max(1, Math.ceil(people.length / pageSize))
  const current = Math.min(page, pages)
  const sortedPeople = sortPersonnel(people)
  return <>
    <div className="personnel-table-scroll directory-table-scroll" role="region" aria-label="人员列表" tabIndex={0}>
      <table className="personnel-table directory-people-table">
        <thead><tr>{['姓名 / 账号', '所属组织', '角色', '状态', '详情'].map(label =>
          <th key={label} scope="col">{label}</th>)}</tr></thead>
        <tbody>{sortedPeople.slice((current - 1) * pageSize, current * pageSize).map(person => <tr key={person.id}>
          <td><strong>{person.displayName}</strong><small>{person.loginName}</small></td>
          <td title={organizationPath(data, person.orgUnitId)}>{data.units.find(unit => unit.id === person.orgUnitId)?.name ?? '未分配组织'}</td>
          <td><div className="badges">{displayedPersonnelRoles(person).map(role => <RoleBadge key={role} role={role} />)}</div></td>
          <td>{person.employmentStatus === 'DEPARTED' || person.status === 'DISABLED'
            ? <PersonStatusBadge person={person} /> : '在职'}</td>
          <td><button className="text-button" type="button" aria-label={'查看详情：' + person.displayName}
            onClick={() => onDetail(person)}>查看详情</button></td>
        </tr>)}</tbody>
      </table>
    </div>
    {pages > 1 && <div className="directory-pagination">
      <button className="button secondary" type="button" disabled={current === 1} onClick={() => setPage(current - 1)}>上一页</button>
      <span>{current} / {pages}</span>
      <button className="button secondary" type="button" disabled={current === pages} onClick={() => setPage(current + 1)}>下一页</button>
    </div>}
  </>
}
