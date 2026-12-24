import assert from 'node:assert/strict'
import test from 'node:test'
import { employeeOptionLabel, organizationCounts, organizationPath, canRestoreAccount, disableReason, displayedPersonnelRoles, sortPersonnel } from '../src/data/personnelDisplay.ts'
import type { Person, Role } from '../src/data/types.ts'
import { createSeed } from '../src/data/seed.ts'

test('directory members use highest business level and name before administrator permission', () => {
  const base = createSeed().people[0]
  const people: Person[] = [
    { ...base, id: 'employee-zhou', displayName: '周宁', roles: ['ADMIN', 'EMPLOYEE'] },
    { ...base, id: 'admin', displayName: '阿管理员', roles: ['ADMIN'] },
    { ...base, id: 'employee-an', displayName: '安宁', jobTitle: '总经理', roles: ['EMPLOYEE'] },
    { ...base, id: 'lead', displayName: '张组长', roles: ['EMPLOYEE', 'TEAM_LEAD'] },
    { ...base, id: 'manager', displayName: '陈经理', roles: ['EMPLOYEE', 'ADMIN', 'DEPARTMENT_MANAGER'] },
    { ...base, id: 'founder', displayName: '王创始人', roles: ['FOUNDER', 'EMPLOYEE'] },
  ]
  const before = structuredClone(people)
  assert.deepEqual(sortPersonnel(Object.freeze(people)).map(person => person.id), [
    'founder', 'manager', 'lead', 'employee-an', 'employee-zhou', 'admin',
  ])
  assert.deepEqual(people, before)
})

test('directory peers follow Chinese pinyin and equal names follow stable personnel IDs', () => {
  const base = createSeed().people[0]
  const people: Person[] = [
    { ...base, id: 'zhang', displayName: '张宁', roles: ['EMPLOYEE'] },
    { ...base, id: 'wang', displayName: '王安', roles: ['EMPLOYEE'] },
    { ...base, id: 'li-b', displayName: '李安', roles: ['EMPLOYEE'] },
    { ...base, id: 'chen', displayName: '陈宁', roles: ['EMPLOYEE'] },
    { ...base, id: 'li-a', displayName: '李安', roles: ['EMPLOYEE'] },
  ]
  assert.deepEqual(sortPersonnel(people).map(person => person.id), ['chen', 'li-a', 'li-b', 'wang', 'zhang'])
})

test('business leaders omit the employee label without changing assigned roles', () => {
  const roles: Role[] = ['EMPLOYEE', 'TEAM_LEAD', 'ADMIN']
  assert.deepEqual(displayedPersonnelRoles({ roles }), ['TEAM_LEAD', 'ADMIN'])
  assert.deepEqual(roles, ['EMPLOYEE', 'TEAM_LEAD', 'ADMIN'])
  assert.deepEqual(displayedPersonnelRoles({ roles: ['EMPLOYEE', 'ADMIN'] }), ['EMPLOYEE', 'ADMIN'])
})

test('counts distinguish direct and descendants, exclude departed, retain in-service disabled and tolerate cycles', () => {
  const data = createSeed(), base = data.people[0]
  data.units = [{ id: 'c', name: '公司', parentId: null, kind: 'COMPANY', version: 0 }, { id: 'd', name: '研发部', parentId: 'c', kind: 'DEPARTMENT', version: 0 }, { id: 't', name: 'Web组', parentId: 'd', kind: 'TEAM', version: 0 }]
  data.people = [
    { ...base, id: '1', orgUnitId: 'd', employmentStatus: 'IN_SERVICE' },
    { ...base, id: '2', orgUnitId: 't', employmentStatus: 'IN_SERVICE', status: 'DISABLED' },
    { ...base, id: '3', orgUnitId: 't', employmentStatus: 'IN_SERVICE' },
    { ...base, id: '4', orgUnitId: 't', employmentStatus: 'DEPARTED' },
  ]
  assert.deepEqual(organizationCounts(data, 'd'), { direct: 1, inclusive: 3 })
  assert.equal(organizationPath(data, 't'), '公司 / 研发部 / Web组')
  data.units[0].parentId = 't'
  assert.equal(organizationCounts(data, 'c').inclusive, 3)
  assert.equal(organizationPath(data, 't'), '公司 / 研发部 / Web组')
})

test('only explicitly in-service disabled accounts are eligible; missing reasons are not fabricated', () => {
  const base = createSeed().people[0]
  assert.equal(canRestoreAccount({ ...base, employmentStatus: 'IN_SERVICE', status: 'DISABLED' }), true)
  for (const employmentStatus of ['DEPARTED', undefined] as const) assert.equal(canRestoreAccount({ ...base, employmentStatus, status: 'DISABLED' }), false)
  assert.equal(canRestoreAccount({ ...base, employmentStatus: 'IN_SERVICE', status: 'ACTIVE' }), false)
  assert.equal(disableReason({ ...base, employmentStatus: 'DEPARTED' }), '办理离职后停用')
  assert.equal(disableReason({ ...base, employmentStatus: 'IN_SERVICE' }), '未记录')
})

test('employee choices distinguish names with organization prefix and login account',()=>{
 const units=[{id:'c',name:'公司',kind:'COMPANY' as const,parentId:null,version:0},{id:'d',name:'服务部',kind:'DEPARTMENT' as const,parentId:'c',version:0},{id:'t',name:'接待组',kind:'TEAM' as const,parentId:'d',version:0}]
 assert.equal(employeeOptionLabel({units},{orgUnitId:'t',displayName:'林晓',loginName:'staff1'}),'服务部 / 接待组 · 林晓 · staff1')
 assert.equal(employeeOptionLabel({units},{orgUnitId:'c',displayName:'林晓',loginName:'founder'}),'公司直属 · 林晓 · founder')
})
