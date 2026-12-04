import { csvRows } from './csvRows.ts'
import type { CsvRecord } from './csvRows.ts'
import { followingOrganization } from './personnelHistory.ts'
import type { AdminData, AdminRepository, Person, PersonInput } from './types.ts'
import type { CreatedAccountReceipt } from './accountHandoff.ts'
import { errorMessage } from '../api/feedback.ts'
import { duplicateIdentityMessage, duplicatePhoneMessage, normalizePersonnelIdentity, normalizePersonnelPhone, validatePersonnelName, validatePersonnelProfile } from './personnelProfile.ts'
import { validatePassword } from '../api/auth.ts'
import { organizationFilterOptions } from './organizationHierarchy.ts'
import { businessRank, canHaveSupervisor, organizationSupervisor } from './supervisors.ts'
import { defaultPersonnelRole, generateLoginName, generateInitialPassword, personnelRole, populatedPersonnelRow, preparePersonnelRow, validateRoleOrganization } from './personnelCreation.ts'
import { roleLabels } from './types.ts'
import { validateLeadershipAssignment } from './personnelResponsibility.ts'

export const bulkPersonnelHeaders = ['姓名', '登录账号', '性别', '身份证号', '电话号码', '业务角色', '所属组织', '直属上级账号']
const matchesHeader = (header: string[]) => header.map((value, index) => index === 5 && value.trim() === '职位' ? '业务角色' : value.trim()).join(',') === bulkPersonnelHeaders.join(',')
export interface BulkPersonnelRow { rowNumber: number; input: PersonInput; initialPassword: string; contract?: import('./types.ts').PersonnelContractImport }
export interface BulkPersonnelPreview { rows: BulkPersonnelRow[]; errors: string[] }

export function previewBulkPersonnel(text: string, data: AdminData): BulkPersonnelPreview {
  if (text.length > 1_000_000) return { rows: [], errors: ['文件过大，请每次最多导入 100 人。'] }
  let parsed: CsvRecord[]
  try { parsed = csvRows(text) } catch (error) { return { rows: [], errors: [error instanceof Error ? error.message : 'CSV 无法读取。'] } }
  const [header, ...entries] = parsed
  if (!header || !matchesHeader(header.cells)) return { rows: [], errors: ['表头不匹配，请下载模板，保留全部 8 列及顺序。'] }
  return previewPersonnelEntries(entries, data)
}

function previewPersonnelEntries(entries: CsvRecord[], data: AdminData): BulkPersonnelPreview {
  const errors: string[] = [], rows: BulkPersonnelRow[] = []
  if (!entries.length || entries.length > 100) return { rows, errors: ['每批需要 1～100 位人员。'] }
  const loginNames = new Set(data.people.map(person => person.loginName.trim().toLowerCase()))
  const existingIdentities = new Set(data.people.map(person => normalizePersonnelIdentity(person.idNumber)))
  const batchIdentities = new Set<string>()
  const existingPhones = new Set(data.people.map(person => normalizePersonnelPhone(person.phoneNumber)))
  const batchPhones = new Set<string>()
  const leadershipOccupants: Pick<Person, 'id' | 'orgUnitId' | 'roles' | 'employmentStatus'>[] = [...data.people]
  const organizations = organizationFilterOptions(data.units)
  entries.forEach(({ cells: entry, rowNumber }) => {
    try {
      if (entry.length !== bulkPersonnelHeaders.length) throw new Error('列数不匹配')
      const [rawName, rawLogin, rawGender, rawIdentity, rawPhone, rawJob, rawOrganization, rawSupervisor] = entry
      const initialPassword = generateInitialPassword()
      validatePersonnelName(rawName)
      const displayName = rawName
      const loginName = rawLogin.trim() || generateLoginName(displayName, Array.from(loginNames, loginName => ({ loginName })))
      if (!loginName || loginName.length > 128) throw new Error('登录账号必填，最多 128 字符。')
      if (loginNames.has(loginName.toLowerCase())) throw new Error('登录账号在现有人员或导入文件中重复')
      validatePassword(initialPassword)
      const gender: PersonInput['gender'] = rawGender.trim() === '男' || rawGender.trim().toUpperCase() === 'MALE' ? 'MALE' : rawGender.trim() === '女' || rawGender.trim().toUpperCase() === 'FEMALE' ? 'FEMALE' : null
      const profile = { gender, idNumber: normalizePersonnelIdentity(rawIdentity), phoneNumber: rawPhone.trim() }
      validatePersonnelProfile(profile)
      if (existingIdentities.has(profile.idNumber)) throw new Error(duplicateIdentityMessage)
      if (batchIdentities.has(profile.idNumber)) throw new Error('身份证号在本批人员中重复。')
      const phone = normalizePersonnelPhone(profile.phoneNumber)
      if (existingPhones.has(phone)) throw new Error(duplicatePhoneMessage)
      if (batchPhones.has(phone)) throw new Error('电话号码在本批人员中重复。')
      const organization = rawOrganization.trim()
      const matches = organizations.filter(unit => unit.accessibleLabel === organization || unit.value === organization || unit.label === organization)
      if (organization && matches.length !== 1) throw new Error('所属组织不存在或名称重复，请使用完整组织路径')
      const role = rawJob.trim() ? personnelRole(rawJob.trim()) : defaultPersonnelRole(data.units, leadershipOccupants, matches[0]?.value ?? '')
      const jobTitle = roleLabels[role]
      const legacySupervisor = canHaveSupervisor([role]) ? data.people.find(person => person.loginName === rawSupervisor.trim()) : undefined
      const orgUnitId = matches[0]?.value ?? followingOrganization(data, [role], legacySupervisor?.id ?? '') ?? ''
      validateRoleOrganization(data, role, orgUnitId)
      const supervisor = organizationSupervisor(data, orgUnitId, [role])
      validateLeadershipAssignment(leadershipOccupants, [role], orgUnitId)
      loginNames.add(loginName.toLowerCase())
      batchIdentities.add(profile.idNumber)
      batchPhones.add(phone)
      rows.push({ rowNumber, initialPassword, input: { displayName, loginName, jobTitle, orgUnitId, supervisorId: supervisor?.id ?? null, roles: [role], ...profile } })
      leadershipOccupants.push({ id: String(rowNumber), orgUnitId, roles: [role] })
    } catch (error) { errors.push(`第 ${rowNumber} 行：${error instanceof Error ? error.message : '资料不符合要求'}`) }
  })
  return { rows, errors }
}

export function bulkPersonnelTemplate() { return bulkPersonnelHeaders.join(',') + '\r\n' }

export function importPersonnelTable(text: string, data: AdminData): string[][] {
  if (text.length > 1_000_000) throw new Error('文件过大，请每批最多 100 人。')
  const [header, ...rows] = csvRows(text)
  if (!header || !matchesHeader(header.cells)) throw new Error('表头不匹配，请使用 CSV 模板。')
  if (!rows.length || rows.length > 100) throw new Error('每批需要 1～100 位人员。')
  const organizations = organizationFilterOptions(data.units)
  return rows.map(({ cells: row, rowNumber }) => {
    if (row.length !== bulkPersonnelHeaders.length) throw new Error(`第 ${rowNumber} 行：列数不匹配。`)
    const cells = [...row.slice(0, 2), '', ...row.slice(2)]
    if (cells[3].trim().toUpperCase() === 'MALE') cells[3] = '男'
    else if (cells[3].trim().toUpperCase() === 'FEMALE') cells[3] = '女'
    else cells[3] = cells[3].trim()
    const matches = organizations.filter(option => [option.value, option.accessibleLabel, option.label].includes(cells[7].trim()))
    cells[7] = matches.length === 1 ? matches[0].value : cells[7].trim()
    cells[8] = cells[8].trim()
    try { if (!canHaveSupervisor([personnelRole(cells[6].trim())])) cells[8] = '' } catch { /* Invalid imported roles remain visible for correction. */ }
    return preparePersonnelRow(cells)
  })
}

export function previewPersonnelTable(cells: string[][], data: AdminData): BulkPersonnelPreview {
  const entries = cells.flatMap((row, index) => populatedPersonnelRow(row)
    ? [{ rowNumber: index + 1, cells: row.filter((_, column) => column !== 2) }]
    : [])
  const { rows, errors } = previewPersonnelEntries(entries, data)
  return { rows: rows.map(row => ({ ...row, initialPassword: cells[row.rowNumber - 1][2] || row.initialPassword })), errors }
}

export async function createBulkPersonnel(rows: BulkPersonnelRow[], repository: Pick<AdminRepository, 'savePerson'>, callbacks: {
  stopped: () => boolean
  onRow: (index: number, status: 'creating' | 'success' | 'failed', message?: string) => void
  onCreated: (data: AdminData, receipt: CreatedAccountReceipt) => void
}) {
  const ordered = Array.from(rows.entries()).sort(([, a], [, b]) => businessRank(b.input.roles) - businessRank(a.input.roles))
  let workspace: AdminData | undefined
  for (const [index, row] of ordered) {
    if (callbacks.stopped()) break
    callbacks.onRow(index, 'creating')
    try {
      const input = { ...row.input, ...(row.contract ? { jobTitle: row.contract.fields.jobTitle ?? '' } : {}),
        ...(workspace ? { supervisorId: organizationSupervisor(workspace, row.input.orgUnitId, row.input.roles)?.id ?? null } : {}) }
      const data = await repository.savePerson(input, undefined, undefined, row.initialPassword, row.contract)
      const created = data.people.find(person => person.loginName === row.input.loginName)
      if (!created || created.displayName !== row.input.displayName) throw new Error('服务器已处理请求，但返回账号无法确认。')
      workspace = data
      callbacks.onCreated(data, { personId: created.id, loginName: created.loginName, displayName: created.displayName, enterpriseDomain: data.enterprise.loginDomain, initialPassword: row.initialPassword })
      callbacks.onRow(index, 'success')
    } catch (reason) {
      callbacks.onRow(index, 'failed', `${errorMessage(reason)} 已停止后续创建，请关闭并刷新资料，核实本行是否已创建后再处理，勿重复导入。`)
      break
    }
  }
}
