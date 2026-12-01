import assert from 'node:assert/strict'
import test from 'node:test'
import { customerImportSourceKey, customerImportTemplate, previewCustomerImport, validateCustomerImportRows } from '../src/data/customerImport.ts'

const valid = '示例客户,个人,线上商城,m-1023'

test('customer import parses UTF-8 CSV with BOM, quotes, whitespace and source labels', () => {
  const [row] = previewCustomerImport('\ufeff' + customerImportTemplate() + '"示例, 商贸",企业,线下活动, b-0205 ',)
  assert.deepEqual(row.command, {
    rowNumber: 2, name: '示例, 商贸', customerType: 'ENTERPRISE', source: 'OFFLINE', sourceCustomerId: 'B-0205',
  })
})

test('customer import identifies original file rows and only deduplicates records within the same source', () => {
  const source = customerImportTemplate() + [valid, '', '"多行\n名称",PERSONAL,TICKETING,M-1023', '其他客户,个人,线上商城,M-1023', '列数,不足'].join('\r\n')
  const rows = previewCustomerImport(source)
  assert.deepEqual(rows.map(row => row.rowNumber), [2, 4, 6, 7])
  assert.ok(rows[0].command)
  assert.ok(rows[1].command)
  assert.match(rows[2].error ?? '', /重复/)
  assert.match(rows[3].error ?? '', /列数/)
})

test('an invalid row does not reserve the ID and invalid headers and row counts are rejected', () => {
  const rows = previewCustomerImport(customerImportTemplate() + '错误行,会员,线上商城,m-1023\n' + valid)
  assert.match(rows[0].error ?? '', /类型/)
  assert.ok(rows[1].command)
  assert.throws(() => previewCustomerImport('名称,类型\n示例,个人'), /表头/)
  assert.throws(() => previewCustomerImport(customerImportTemplate()), /1–100/)
  assert.throws(() => previewCustomerImport(customerImportTemplate() + Array(101).fill(valid).join('\n')), /1–100/)
})

test('corrected or removed preview rows are revalidated without changing their original CSV line numbers', () => {
  const rows = previewCustomerImport(customerImportTemplate() + [valid, '', '第二位客户,个人,线上商城,M-1023', '缺列,个人,线上商城'].join('\n'))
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
