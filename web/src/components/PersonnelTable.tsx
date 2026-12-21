import { useState } from 'react'
import type { AdminData, Person } from '../data/types.ts'
import { displayedPersonnelRoles, organizationPath } from '../data/personnelDisplay.ts'
import { RoleBadge } from './RoleBadge.tsx'

const pageSize = 20

export function PersonnelTable({ people, data, onDetail }: { people: Person[]; data: AdminData; onDetail: (person: Person) => void }) {
  const [page, setPage] = useState(1)
  const pages = Math.max(1, Math.ceil(people.length / pageSize)), current = Math.min(page, pages)
  return <>
    <div className="personnel-table-scroll personnel-directory-table" role="region" aria-label="人员列表">
      <table className="personnel-table">
        <thead><tr>
          <th scope="col">姓名 / 账号</th><th scope="col" className="personnel-org-col">所属组织</th>
          <th scope="col" className="personnel-role-col">角色</th><th scope="col">状态</th><th scope="col">操作</th>
        </tr></thead>
        <tbody>{people.slice((current - 1) * pageSize, current * pageSize).map(person => <tr key={person.id}>
          <td><strong>{person.displayName}</strong><small>{person.loginName}</small></td>
          <td className="personnel-org-col">{organizationPath(data, person.orgUnitId)}</td>
          <td className="personnel-role-col"><div className="badges">{displayedPersonnelRoles(person).map(role => <RoleBadge key={role} role={role} />)}</div></td>
          <td><span className="badge neutral">{person.employmentStatus === 'DEPARTED' ? '已离职' : person.status === 'DISABLED' ? '账号停用' : '在职'}</span></td>
          <td><button className="text-button" aria-label={`查看详情：${person.displayName}`} onClick={() => onDetail(person)}>查看详情</button></td>
        </tr>)}</tbody>
      </table>
    </div>
    {people.length > pageSize && <div className="table-footer"><span>共 {people.length} 人</span><div className="pagination">
      <button aria-label="上一页人员" disabled={current === 1} onClick={() => setPage(current - 1)}>‹</button>
      <span>{current} / {pages}</span>
      <button aria-label="下一页人员" disabled={current === pages} onClick={() => setPage(current + 1)}>›</button>
    </div></div>}
  </>
}
