import assert from 'node:assert/strict'
import test from 'node:test'
import { customerImportBlankRows, customerImportDraftRow, customerImportSourceKey, customerImportTemplate, previewCustomerImport, previewDemoCustomers, validateCustomerImportRows } from '../src/data/customerImport.ts'

const shortTemplate = '客户名称,来源,来源客户编号,联系人,联系电话\r\n'
const valid = '示例客户,线上商城,m-1023,,13800000000'

test('empty manual rows are skipped, and each populated draft keeps its generated number', () => {
  const blank = customerImportDraftRow(2)
  const filled = customerImportDraftRow(3)
  filled.cells.splice(0, 2, '示例客户', '线下活动'); filled.cells[4]='13800000000'
  const second = customerImportDraftRow(4, [...filled.cells])
  second.cells[4] = '13800000001'
  const [empty, first, other] = validateCustomerImportRows([blank, filled, second])
  assert.equal(empty.command, undefined)
  assert.equal(empty.error, undefined)
  assert.match(first.command?.sourceCustomerId ?? '', /^CRM-[A-F0-9]{24}$/)
  assert.notEqual(other.command?.sourceCustomerId, first.command?.sourceCustomerId)
  filled.cells[3] = '李经理'
  assert.equal(validateCustomerImportRows([filled])[0].command?.sourceCustomerId, first.command?.sourceCustomerId)
  filled.cells[2] = 'known-001'
  assert.equal(validateCustomerImportRows([filled])[0].command?.sourceCustomerId, 'KNOWN-001')
})

test('CSV fills missing numbers while retaining supplied numbers and file line references', () => {
  const [supplied, missing, trailingEmpty] = previewCustomerImport(shortTemplate + `${valid}\n\n访客,线下活动,,,13800000001\n访客二,线下活动,,,13800000002`)
  assert.equal(supplied.command?.sourceCustomerId, 'M-1023')
  assert.equal(missing.rowNumber, 4)
  assert.match(missing.command?.sourceCustomerId ?? '', /^CRM-/)
  assert.match(trailingEmpty.command?.sourceCustomerId ?? '', /^CRM-/)
  assert.equal(validateCustomerImportRows([missing])[0].command?.sourceCustomerId, missing.command?.sourceCustomerId)
})

test('CRM demo data passes preview validation and includes distinct business examples', () => {
  const rows = previewDemoCustomers()
  assert.deepEqual(rows.map(row => row.command?.source), ['MALL', 'TICKETING', 'OFFLINE'])
  assert.ok(rows.every(row => row.command && !('customerType' in row.command)))
  assert.deepEqual(rows.map(row => row.command?.details?.isMember), [true, true, false])
  assert.equal(new Set(rows.map(row => customerImportSourceKey(row.cells))).size, rows.length)
})

test('customer import parses UTF-8 CSV with BOM, quotes, whitespace and source labels', () => {
  const [row] = previewCustomerImport('\ufeff' + shortTemplate + '"示例, 访客",线下活动, b-0205 ,,13800000000',)
  assert.deepEqual(row.command, {
    rowNumber: 2, name: '示例, 访客', source: 'OFFLINE', sourceCustomerId: 'B-0205', details: {contactName:undefined,phone:'13800000000',email:undefined,membershipNumber:undefined,isMember:false,membershipExpiresOn:undefined},
  })
})

test('customer import identifies original file rows and scopes customer numbers by source', () => {
  const source = shortTemplate + [valid, '', '"多行\n名称",TICKETING,M-1023,,13800000001', '其他客户,线上商城,M-1023,,13800000000', '列数不足'].join('\r\n')
  const rows = previewCustomerImport(source)
  assert.deepEqual(rows.map(row => row.rowNumber), [2, 4, 6, 7])
  assert.ok(rows[0].command)
  assert.ok(rows[1].command)
  assert.match(rows[2].error ?? '', /重复/)
  assert.match(rows[3].error ?? '', /列数/)
})

test('an invalid row does not reserve the ID and invalid headers and row counts are rejected', () => {
  const rows = previewCustomerImport(shortTemplate + '错误行,会员,m-1023\n' + valid)
  assert.match(rows[0].error ?? '', /来源/)
  assert.ok(rows[1].command)
  assert.throws(() => previewCustomerImport('名称,类型\n示例,个人'), /表头/)
  assert.throws(() => previewCustomerImport(customerImportTemplate()), /1–100/)
  assert.throws(() => previewCustomerImport(shortTemplate + Array(101).fill(valid).join('\n')), /1–100/)
})

test('corrected or removed preview rows are revalidated without changing their original CSV line numbers', () => {
  const rows = previewCustomerImport(shortTemplate + [valid, '', '第二位客户,线上商城,M-1023,,13800000000', '缺列,线上商城,,,13800000000'].join('\n'))
  const corrected = validateCustomerImportRows([
    rows[0],
    { rowNumber: rows[1].rowNumber, cells: ['第二位客户', '线上商城', 'M-2000','','13800000001','','','',''] },
    { rowNumber: rows[2].rowNumber, cells: ['补齐列', '线下活动', 'B-2000','','13800000002','','','',''] },
  ])
  assert.deepEqual(corrected.map(row => row.command?.rowNumber), [2, 4, 5])
  assert.deepEqual(validateCustomerImportRows(rows.slice(1, 2)).map(row => row.command?.rowNumber), [4])
  assert.deepEqual(validateCustomerImportRows([]), [])
})

test('source identity is unaffected by customer edits, spelling of the source label or ID casing', () => {
  const original = ['甲', '线上商城', 'M-1']
  assert.equal(customerImportSourceKey(original), customerImportSourceKey(['乙', ' MALL ', 'm-1 ']))
  assert.notEqual(customerImportSourceKey(original), customerImportSourceKey(['甲', '票务', 'M-1']))
  assert.notEqual(customerImportSourceKey(original), customerImportSourceKey(['甲', '线上商城', 'M-2']))
})

test('required phone, optional email and binary membership validate at boundaries', () => {
  const cells=['客户','其他','C1','','13800000000','','','是','2028-02-29']
  const check=(index:number,value:string)=>validateCustomerImportRows([customerImportDraftRow(2,cells.map((cell,i)=>i===index?value:cell))])[0]
  assert.ok(check(5,'').command)
  for(const phone of ['', '1234567890','123456789012','1380000000a','+8613800000000','１３８００００００００']) assert.match(check(4,phone).error??'',/11 位/)
  for(const email of ['abc','a@','@b.test','a@@b.test','a b@c.test']) assert.match(check(5,email).error??'',/邮箱/)
  assert.ok(check(5,'name@example.com').command)
  assert.equal(check(7,'否').command?.details?.membershipExpiresOn,undefined)
  assert.equal(check(7,'否').command?.details?.isMember,false)
  const nonMember=[...cells];nonMember[6]='OLD';nonMember[7]='否'
  assert.equal(validateCustomerImportRows([customerImportDraftRow(2,nonMember)])[0].command?.details?.membershipNumber,undefined)
  assert.match(check(8,'2027-02-29').error??'',/到期日/)
  assert.equal(check(8,'').command?.details?.isMember,true)
})

test('profile template is one row per customer and rejects mall purchase headers', () => {
  const header=customerImportTemplate()
  assert.ok(!header.includes('客户类型'))
  assert.throws(() => previewCustomerImport('客户名称,客户类型,来源,来源客户编号\n旧记录,企业,其他,B1'), /表头/)
  assert.ok(header.includes('客户名称'))
  assert.ok(header.includes('会员编号'))
  assert.ok(!header.includes('订单编号'))
  assert.ok(!header.includes('商品信息'))
  const record=previewCustomerImport(header+'新客户,其他,,本人,13800000000,a@example.test,M001,是,2027-12-31')[0]
  assert.equal(record.command?.name,'新客户')
  assert.equal(record.command?.details?.membershipNumber,'M001')
  assert.equal(record.command?.details?.mallRecords,undefined)
  assert.throws(()=>previewCustomerImport('序号,用户名称,订单编号\n1,某客户,O1'),/表头不匹配/)
})


test('manual batch rows preserve API line numbers and ignore blank rows',()=>{
  const rows=customerImportBlankRows()
  assert.deepEqual(rows.map(row=>row.rowNumber),[2,3,4])
  rows[0].cells.splice(0,2,'手填客户','其他'); rows[0].cells[4]='13800000000'
  const valid=validateCustomerImportRows(rows).flatMap(row=>row.command?[row.command]:[])
  assert.equal(valid.length,1);assert.equal(valid[0].rowNumber,2)
  const sourceId=valid[0].sourceCustomerId
  rows[0].cells[3]='联系人'
  assert.equal(validateCustomerImportRows(rows)[0].command?.sourceCustomerId,sourceId)
})

test('same names and empty emails are valid while contacts conflict across sources', () => {
  const row = (n:number, phone:string, email:string) => customerImportDraftRow(n,
    ['同名客户', n === 2 ? 'MALL' : 'OTHER', String(n), '', phone, email, '', '', ''])
  const rows = validateCustomerImportRows([
    row(2,'13800000001',' A@Example.test '), row(3,'13800000002',''), row(4,'13800000003','   '),
    row(5,'13800000001',''), row(6,'13800000004','a@example.TEST'), row(7,'13800000001','a@example.test')
  ])
  assert.ok(rows.slice(0,3).every(r => r.command))
  assert.match(rows[3].error ?? '', /手机号/)
  assert.match(rows[4].error ?? '', /邮箱/)
  assert.match(rows[5].error ?? '', /手机号、邮箱/)
  assert.ok(rows.slice(3).every(r => !r.command))
})
