import assert from 'node:assert/strict'
import test from 'node:test'
import { customerImportBlankRows, customerImportDraftRow, customerImportSourceKey, customerImportTemplate, previewCustomerImport, previewDemoCustomers, validateCustomerImportRows } from '../src/data/customerImport.ts'

const legacyTemplate = '客户名称,客户类型,来源,来源客户编号\r\n'
const valid = '示例客户,个人,线上商城,m-1023'

test('empty manual rows are skipped, and each populated draft keeps its generated number', () => {
  const blank = customerImportDraftRow(2)
  const filled = customerImportDraftRow(3)
  filled.cells.splice(0, 3, '示例公司', '企业', '线下活动')
  const second = customerImportDraftRow(4, [...filled.cells])
  const [empty, first, other] = validateCustomerImportRows([blank, filled, second])
  assert.equal(empty.command, undefined)
  assert.equal(empty.error, undefined)
  assert.match(first.command?.sourceCustomerId ?? '', /^CRM-[A-F0-9]{24}$/)
  assert.notEqual(other.command?.sourceCustomerId, first.command?.sourceCustomerId)
  filled.cells[4] = '李经理'
  assert.equal(validateCustomerImportRows([filled])[0].command?.sourceCustomerId, first.command?.sourceCustomerId)
  filled.cells[3] = 'known-001'
  assert.equal(validateCustomerImportRows([filled])[0].command?.sourceCustomerId, 'KNOWN-001')
})

test('CSV fills missing numbers while retaining supplied numbers and file line references', () => {
  const [supplied, missing, trailingEmpty] = previewCustomerImport(legacyTemplate + `${valid}\n\n访客,企业,线下活动\n访客二,企业,线下活动,`)
  assert.equal(supplied.command?.sourceCustomerId, 'M-1023')
  assert.equal(missing.rowNumber, 4)
  assert.match(missing.command?.sourceCustomerId ?? '', /^CRM-/)
  assert.match(trailingEmpty.command?.sourceCustomerId ?? '', /^CRM-/)
  assert.equal(validateCustomerImportRows([missing])[0].command?.sourceCustomerId, missing.command?.sourceCustomerId)
})

test('CRM demo data passes preview validation and includes distinct business examples', () => {
  const rows = previewDemoCustomers()
  assert.deepEqual(rows.map(row => row.command?.source), ['MALL', 'TICKETING', 'OFFLINE'])
  assert.deepEqual(rows.map(row => row.command?.customerType), ['PERSONAL', 'PERSONAL', 'ENTERPRISE'])
  assert.deepEqual(rows.map(row => row.command?.details?.membershipTier), ['金卡会员', '演出年卡', undefined])
  assert.equal(new Set(rows.map(row => customerImportSourceKey(row.cells))).size, rows.length)
})

test('customer import parses UTF-8 CSV with BOM, quotes, whitespace and source labels', () => {
  const [row] = previewCustomerImport('\ufeff' + legacyTemplate + '"示例, 商贸",企业,线下活动, b-0205 ',)
  assert.deepEqual(row.command, {
    rowNumber: 2, name: '示例, 商贸', customerType: 'ENTERPRISE', source: 'OFFLINE', sourceCustomerId: 'B-0205',
  })
})

test('customer import identifies original file rows and only deduplicates records within the same source', () => {
  const source = legacyTemplate + [valid, '', '"多行\n名称",PERSONAL,TICKETING,M-1023', '其他客户,个人,线上商城,M-1023', '列数,不足'].join('\r\n')
  const rows = previewCustomerImport(source)
  assert.deepEqual(rows.map(row => row.rowNumber), [2, 4, 6, 7])
  assert.ok(rows[0].command)
  assert.ok(rows[1].command)
  assert.match(rows[2].error ?? '', /重复/)
  assert.match(rows[3].error ?? '', /列数/)
})

test('an invalid row does not reserve the ID and invalid headers and row counts are rejected', () => {
  const rows = previewCustomerImport(legacyTemplate + '错误行,会员,线上商城,m-1023\n' + valid)
  assert.match(rows[0].error ?? '', /类型/)
  assert.ok(rows[1].command)
  assert.throws(() => previewCustomerImport('名称,类型\n示例,个人'), /表头/)
  assert.throws(() => previewCustomerImport(customerImportTemplate()), /1–100/)
  assert.throws(() => previewCustomerImport(legacyTemplate + Array(101).fill(valid).join('\n')), /1–100/)
})

test('corrected or removed preview rows are revalidated without changing their original CSV line numbers', () => {
  const rows = previewCustomerImport(legacyTemplate + [valid, '', '第二位客户,个人,线上商城,M-1023', '缺列,个人,线上商城'].join('\n'))
  const corrected = validateCustomerImportRows([
    rows[0],
    { rowNumber: rows[1].rowNumber, cells: ['第二位客户', '个人', '线上商城', 'M-2000'] },
    { rowNumber: rows[2].rowNumber, cells: ['补齐列', '企业', '线下活动', 'B-2000'] },
  ])
  assert.deepEqual(corrected.map(row => row.command?.rowNumber), [2, 4, 5])
  assert.deepEqual(validateCustomerImportRows(rows.slice(1, 2)).map(row => row.command?.rowNumber), [4])
  assert.deepEqual(validateCustomerImportRows([]), [])
})

test('source identity is unaffected by customer edits, spelling of the source label or ID casing', () => {
  const original = ['甲', '个人', '线上商城', 'M-1']
  assert.equal(customerImportSourceKey(original), customerImportSourceKey(['乙', '企业', ' MALL ', 'm-1 ']))
  assert.notEqual(customerImportSourceKey(original), customerImportSourceKey(['甲', '个人', '票务', 'M-1']))
  assert.notEqual(customerImportSourceKey(original), customerImportSourceKey(['甲', '个人', '线上商城', 'M-2']))
})

test('expanded CSV maps and validates optional contact and membership columns', () => {
  const [row] = previewCustomerImport(customerImportTemplate() + valid + ',李女士,+86 13800000000,member@example.test,000025,年卡,有效,2028-02-29')
  assert.deepEqual(row.command?.details, {
    contactName: '李女士', phone: '+86 13800000000', email: 'member@example.test',
    membershipNumber: '000025', membershipTier: '年卡', membershipStatus: 'ACTIVE', membershipExpiresOn: '2028-02-29',
  })
  assert.ok(previewCustomerImport(customerImportTemplate() + valid)[0].command)
  const [invalid] = previewCustomerImport(customerImportTemplate() + '\n' + [valid, '', '', '', '', '', '', '2027-02-29'].join(','))
  assert.equal(invalid.rowNumber, 3)
  assert.match(invalid.error ?? '', /会员到期日/)
  const corrected = [...invalid.cells]
  corrected[10] = '2028-02-29'
  assert.equal(validateCustomerImportRows([{ ...invalid, cells: corrected }])[0].command?.details?.membershipExpiresOn, '2028-02-29')
  corrected[10] = ''
  const cleared = validateCustomerImportRows([{ ...invalid, cells: corrected }])[0]
  assert.ok(cleared.command)
  assert.equal(cleared.command.details?.membershipExpiresOn, undefined)
  const [subset] = previewCustomerImport(legacyTemplate.trimEnd() + ',会员编号,电子邮箱\n' + valid + ',001,member@example.test')
  assert.equal(subset.command?.details?.membershipNumber, '001')
  assert.equal(subset.command?.details?.email, 'member@example.test')
})

test('profile template is one row per customer and rejects mall purchase headers', () => {
  const header=customerImportTemplate()
  assert.ok(header.includes('客户名称'))
  assert.ok(header.includes('会员编号'))
  assert.ok(!header.includes('订单编号'))
  assert.ok(!header.includes('商品信息'))
  const record=previewCustomerImport(header+'新客户,个人,其他,,本人,13800000000,a@example.test,M001,金卡,有效,2027-12-31')[0]
  assert.equal(record.command?.name,'新客户')
  assert.equal(record.command?.details?.membershipNumber,'M001')
  assert.equal(record.command?.details?.mallRecords,undefined)
  assert.throws(()=>previewCustomerImport('序号,用户名称,订单编号\n1,某客户,O1'),/表头不匹配/)
})


test('manual batch rows preserve API line numbers and ignore blank rows',()=>{
  const rows=customerImportBlankRows()
  assert.deepEqual(rows.map(row=>row.rowNumber),[2,3,4])
  rows[0].cells.splice(0,3,'手填客户','个人','其他')
  const valid=validateCustomerImportRows(rows).flatMap(row=>row.command?[row.command]:[])
  assert.equal(valid.length,1);assert.equal(valid[0].rowNumber,2)
  const sourceId=valid[0].sourceCustomerId
  rows[0].cells[4]='联系人'
  assert.equal(validateCustomerImportRows(rows)[0].command?.sourceCustomerId,sourceId)
})
