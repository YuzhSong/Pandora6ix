import assert from 'node:assert/strict'
import test from 'node:test'
import { groupMallRows, mallHeaders, readMallWorkbook, readMallCsv, retainedCustomerHeaders } from '../src/data/mallCustomerImport.ts'
import { canonicalCustomerGrants, customerGrantGroups } from '../src/data/customerVisibleFields.ts'
import { validateCustomerImportRows } from '../src/data/customerImport.ts'
import ExcelJS from 'exceljs'

function row(number: number, order: string, phone = '13800000000') {
  return { rowNumber: number, values: mallHeaders.map(header => ({ '用户名称': '会员甲', '订单编号': order, '手机号': phone, '会员到期日': '2027-12-31', '收货人': '收货甲', '收货地址': '示例地址', '实付金额': '19.90' })[header] ?? '') }
}

test('mall import retains all columns and groups only equal user and phone without assigning an employee', async () => {
  const records = await groupMallRows([row(2, '000001'), row(3, '000002'), row(4, '000003', '13900000000')])
  assert.equal(records.length, 2)
  assert.equal(records[0].mallRecords?.length, 2)
  assert.equal(records[0].mallRecords?.[0]['实付金额'], '19.90')
  const preview = validateCustomerImportRows(records)
  assert.ok(preview.every(value => value.command && !value.error))
  assert.equal(preview[0].command?.ownerUserId, undefined)
  assert.equal(preview[0].command?.details?.mallRecords?.[0]['订单编号'], '000001')
  assert.equal((await groupMallRows([row(20, '000001')]))[0].cells[2], records[0].cells[2])
})

test('empty templates and conflicting duplicate orders fail instead of silently merging', async () => {
  await assert.rejects(groupMallRows([{rowNumber: 2, values: mallHeaders.map(() => '')}]), /没有可导入/)
  await assert.rejects(groupMallRows([row(2, 'A'), row(3, 'A', '13900000000')]), /内容冲突/)
  await assert.rejects(groupMallRows([row(2, 'A', ''), row(3, 'B', '')]), /无法安全合并/)
  assert.equal((await groupMallRows([row(2, 'A'), row(3, 'A')]))[0].mallRecords?.length, 1)
})

test('XLSX reader preserves text identifiers and ignores formatted empty rows', async () => {
  const book = new ExcelJS.Workbook()
  const sheet = book.addWorksheet('会员订单')
  sheet.addRow([...mallHeaders])
  sheet.addRow(row(2, '000001').values)
  sheet.getCell('A338').font = {bold:true}
  const records = await readMallWorkbook(await book.xlsx.writeBuffer() as ArrayBuffer)
  assert.equal(records.length, 1)
  assert.equal(records[0].mallRecords?.[0]['订单编号'], '000001')
})

test('legacy type columns never turn a company into a person during import', async () => {
  const book = new ExcelJS.Workbook()
  const sheet = book.addWorksheet('会员订单')
  const headers = [...mallHeaders, '客户类型']
  const values = [...row(2, '000001').values, '企业']
  sheet.addRow(headers)
  sheet.addRow(values)
  await assert.rejects(readMallWorkbook(await book.xlsx.writeBuffer() as ArrayBuffer), /新版/)
  await assert.rejects(readMallCsv(headers.join(',')+'\n'+values.join(',')), /模板/)
  assert.deepEqual(canonicalCustomerGrants(['phone', 'customerType']), ['phone'])
})

test('teacher CSV supports the four retained fields without requiring technical source identifiers', async () => {
  const headers = [...mallHeaders,...retainedCustomerHeaders]
  const values = [...row(2,'000009').values,'线上商城','000123','是','member@example.test']
  const records = await readMallCsv(headers.join(',')+'\r\n'+values.join(','))
  const [preview] = validateCustomerImportRows(records)
  assert.equal(preview.error,undefined)
  assert.equal(preview.command?.details?.membershipNumber,'000123')
  assert.equal(preview.command?.details?.isMember,true)
  assert.equal(preview.command?.details?.email,'member@example.test')
  assert.ok(preview.command && !('customerType' in preview.command))
  assert.equal(preview.command?.source,'MALL')
})

test('shipping and profile phones stay independent and retired fields cannot be assigned', () => {
  assert.deepEqual(canonicalCustomerGrants(['phone','mall:手机号','mall:会员到期日','membershipExpiresOn','membershipNumber','email','mall:序号']),
    ['phone','mall:手机号','membershipExpiresOn','membershipNumber','email'])
  const fields = customerGrantGroups.flatMap(group => group.fields.map(([key])=>key))
  assert.equal(new Set(fields).size,fields.length)
  assert.equal(fields.length,23)
  assert.deepEqual(canonicalCustomerGrants(['records:activities','mall:活动参与次数','mall:未中奖次数','mall:会员备注','mall:会员权益已省金额']),[])
  assert.deepEqual(canonicalCustomerGrants(['mall:本单已省金额','contactName']),['mall:本单已省金额','contactName'])
  assert.deepEqual(canonicalCustomerGrants(['mall:手机号']),['mall:手机号'])
})
import { appendMallOrders } from '../src/data/mallCustomerImport.ts'

test('appending mall orders preserves history, skips identical numbers and rejects conflicts', () => {
  const existing=[{'订单编号':'O-01','商品信息':'年卡','订单金额':'99','会员备注':'旧备注'}]
  const same={'订单编号':'O-01','商品信息':'年卡','订单金额':'99','会员备注':'更新后的会员备注'}
  const fresh={'订单编号':'O-02','商品信息':'活动门票','订单金额':'29'}
  const result=appendMallOrders(existing,[same,fresh])
  assert.equal(result.added,1);assert.equal(result.skipped,1)
  assert.deepEqual(result.records,[existing[0],fresh]);assert.equal(existing.length,1)
  assert.throws(()=>appendMallOrders(existing,[{...same,'订单金额':'100'}]),/内容不同/)
  assert.throws(()=>appendMallOrders(existing,[{'商品信息':'无编号'}]),/订单编号不能为空/)
  const hundred=Array.from({length:100},(_,i)=>({'订单编号':`O-${i}`}))
  assert.throws(()=>appendMallOrders(hundred,[{'订单编号':'NEW'}]),/100 条/)
})
