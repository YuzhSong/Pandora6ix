import type { AdminData, Person } from './types.ts'
import { managerRole } from './personnelResponsibility.ts'
import { businessRank } from './supervisors.ts'

export function sortPersonnel(people: readonly Person[]): Person[] {
  return [...people].sort((left, right) => businessRank(right.roles) - businessRank(left.roles)
    || left.displayName.localeCompare(right.displayName, 'zh-CN-u-co-pinyin')
    || left.id.localeCompare(right.id))
}

export function displayedPersonnelRoles(person: Pick<Person, 'roles'>) {
  return managerRole(person) ? person.roles.filter(role => role !== 'EMPLOYEE') : person.roles
}

export function employeeOptionLabel(data: Pick<AdminData,'units'>,person:Pick<Person,'orgUnitId'|'displayName'|'loginName'>):string {
 const unit=data.units.find(value=>value.id===person.orgUnitId)
 const organization=unit?.kind==='COMPANY'?'公司直属':organizationPath({units:data.units.filter(value=>value.kind!=='COMPANY')},person.orgUnitId)
 return `${organization} · ${person.displayName} · ${person.loginName}`
}
export const supervisorOptionLabel=employeeOptionLabel

export function organizationPath(data: Pick<AdminData, 'units'>, id: string): string {
  const names: string[] = [], seen = new Set<string>()
  let unit = data.units.find(value => value.id === id)
  while (unit && !seen.has(unit.id)) {
    seen.add(unit.id); names.unshift(unit.name)
    unit = data.units.find(value => value.id === unit!.parentId)
  }
  return names.join(' / ') || '未分配'
}

export function organizationCounts(data: Pick<AdminData, 'units' | 'people'>, id: string) {
  const ids = new Set([id]), pending = [id]
  while (pending.length) {
    const parent = pending.pop()
    for (const unit of data.units) if (unit.parentId === parent && !ids.has(unit.id)) { ids.add(unit.id); pending.push(unit.id) }
  }
  const members = data.people.filter(person => person.employmentStatus !== 'DEPARTED' && ids.has(person.orgUnitId))
  return { direct: members.filter(person => person.orgUnitId === id).length, inclusive: members.length }
}

export function canRestoreAccount(person: Person) {
  return person.status === 'DISABLED' && person.employmentStatus === 'IN_SERVICE'
}

export function disableReason(person: Person) {
  if (person.employmentStatus === 'DEPARTED') return '办理离职后停用'
  return '未记录'
}
