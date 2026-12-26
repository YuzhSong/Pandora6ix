import assert from 'node:assert/strict'
import { test } from 'node:test'
import ExcelJS from 'exceljs'
import { mallHeaders } from '../src/data/mallCustomerImport.ts'
import { readMallOrderWorkbook } from '../src/data/mallOrderWorkbook.ts'

async function workbookFile(rows: unknown[][], heading: readonly string[] = mallHeaders) {
  const workbook = new ExcelJS.Workbook()
  const sheet = workbook.addWorksheet('宇宙大爆炸和星球大战订单')
  sheet.addRow([...heading])
  rows.forEach(row => sheet.addRow(row))
  return new File([await workbook.xlsx.writeBuffer()], '商城订单.xlsx')
}

test('keeps individual Excel rows and preserves textual order identifiers', async () => {
  const columns = (customer: string, order: string) => mallHeaders.map(key =>
    ({ 用户名称: customer, 会员备注: '同名客户', 订单编号: order, 订单金额: 120, 下单时间: new Date('2025-09-01T10:30:00Z') })[key as '用户名称'],
  )
  const file = await workbookFile([columns('cus0000', '00000000000008'), [], columns('cus0001', '00000000000009')])
  const rows = await readMallOrderWorkbook(file)
  assert.deepEqual(rows.map(row => [row.rowNumber, row.values['用户名称'], row.values['订单编号']]), [
    [2, 'cus0000', '00000000000008'], [4, 'cus0001', '00000000000009'],
  ])
  assert.equal(rows[0].values['下单时间'], '2025-09-01T10:30:00')
  assert.equal(rows[0].values['订单金额'], '120')
})

test('rejects the formatted blank template and an unrelated spreadsheet', async () => {
  await assert.rejects(readMallOrderWorkbook(await workbookFile([[1], [2]])), /没有可导入/)
  await assert.rejects(readMallOrderWorkbook(await workbookFile([], ['错误表头'])), /导出模板/)
})

test('reads explicit per-order savings without treating the old member snapshot as an order discount', async () => {
  const legacy = mallHeaders.map(key => key === '订单编号' ? '00001' : key === '会员权益已省金额' ? 999 : '')
  const [oldRow] = await readMallOrderWorkbook(await workbookFile([legacy]))
  assert.equal(oldRow.savings, undefined)
  assert.equal(oldRow.values['会员权益已省金额'], '999')

  const heading = [...mallHeaders, '本单已省金额']
  const rows = await readMallOrderWorkbook(await workbookFile([[...legacy, 12.3], [...legacy, 0], [...legacy, '']], heading))
  assert.deepEqual(rows.map(row => row.savings), ['12.3', '0', undefined])

  await assert.rejects(
    readMallOrderWorkbook(await workbookFile([[...legacy, { formula: '5+5', result: 10 }]], heading)),
    /本单已省金额.*包含公式/,
  )
  await assert.rejects(
    readMallOrderWorkbook(await workbookFile([[...legacy, 1, 2]], [...heading, '本单已省金额'])),
    /本单已省金额.*只能出现一次/,
  )
})

test('accepts the discount column next to the order amount', async () => {
  const position = mallHeaders.indexOf('订单金额') + 1
  const heading: string[] = [...mallHeaders]
  heading.splice(position, 0, '本单已省金额')
  const row = heading.map(key => ({
    用户名称: 'cus0021', 订单编号: '00001', 订单金额: 120, 本单已省金额: 12.3, 实付金额: 100,
  })[key as '订单编号'] ?? '')
  const [result] = await readMallOrderWorkbook(await workbookFile([row], heading))
  assert.equal(result.savings, '12.3')
  assert.equal(result.values['订单金额'], '120')
  assert.equal(result.values['实付金额'], '100')
})


test('reads savings with a yuan unit in the Excel header', async () => {
  for (const label of ['本单已省金额（元）', '本单已省金额(元)']) {
    const heading = [...mallHeaders, label]
    const row = [...mallHeaders.map(key => key === '订单编号' ? 'ORDER-1' : ''), 13.25]
    const [value] = await readMallOrderWorkbook(await workbookFile([row], heading))
    assert.equal(value.savings, '13.25')
  }
})
