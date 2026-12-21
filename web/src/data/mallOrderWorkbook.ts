import { mallHeaders } from './mallCustomerImport.ts'
import { ORDER_SAVINGS_LABEL } from './mallMoney.ts'

export interface MallOrderRow {
  rowNumber: number
  values: Record<string, string>
  savings?: string
}

export async function readMallOrderWorkbook(file: File): Promise<MallOrderRow[]> {
  if (!/\.xlsx$/i.test(file.name) || file.size > 5_000_000) {
    throw new Error('请选择 5 MB 以内的商城 Excel（.xlsx）。')
  }
  const { default: ExcelJS } = await import('exceljs')
  const workbook = new ExcelJS.Workbook()
  await workbook.xlsx.load(await file.arrayBuffer())
  const sheets = workbook.worksheets.filter(sheet =>
    mallHeaders.every((label, index) => sheet.getRow(1).getCell(index + 1).text.trim() === label),
  )
  if (sheets.length !== 1) throw new Error('请使用商城订单导出模板，文件须有且仅有一张表头匹配的工作表。')

  const [sheet] = sheets
  const savingsColumns: number[] = []
  sheet.getRow(1).eachCell((cell, column) => {
    if (cell.text.trim() === ORDER_SAVINGS_LABEL) savingsColumns.push(column)
  })
  if (savingsColumns.length > 1) throw new Error(`「${ORDER_SAVINGS_LABEL}」表头只能出现一次。`)
  const [savingsColumn] = savingsColumns

  const rows: MallOrderRow[] = []
  const identifierColumns = new Set(['用户名称', '订单编号', '手机号', '交易单号', '快递单号'])
  sheet.eachRow((row, rowNumber) => {
    if (rowNumber === 1) return
    const pairs = mallHeaders.map((label, index) => {
      const cell = row.getCell(index + 1)
      if (cell.type === ExcelJS.ValueType.Formula || cell.type === ExcelJS.ValueType.Error) {
        throw new Error(`第 ${rowNumber} 行「${label}」包含公式或错误值，请使用商城原始导出数据。`)
      }
      if (cell.value instanceof Date) {
        // Excel stores a wall-clock value, rather than a time zone.
        return [label, cell.value.toISOString().slice(0, label === '会员到期日' ? 10 : 19)]
      }
      if (typeof cell.value === 'number' && identifierColumns.has(label) && !Number.isSafeInteger(cell.value)) {
        throw new Error(`第 ${rowNumber} 行「${label}」精度不足，请将编号按文本导出。`)
      }
      const amount = label === '订单金额' || label === '实付金额'
      return [label, amount && typeof cell.value === 'number' ? String(cell.value) : cell.text.trim()]
    })
    const savingsCell = savingsColumn === undefined ? null : row.getCell(savingsColumn)
    if (savingsCell?.type === ExcelJS.ValueType.Formula || savingsCell?.type === ExcelJS.ValueType.Error) {
      throw new Error(`第 ${rowNumber} 行「${ORDER_SAVINGS_LABEL}」包含公式或错误值，请填写金额数值。`)
    }
    const savings = typeof savingsCell?.value === 'number' ? String(savingsCell.value) : savingsCell?.text.trim()
    if (savings || pairs.slice(1).some(([, value]) => value)) {
      rows.push({ rowNumber, values: Object.fromEntries(pairs), ...(savings ? { savings } : {}) })
    }
    if (rows.length > 1000) throw new Error('每批最多 1000 条订单，请拆分 Excel 后重试。')
  })
  if (rows.length === 0) throw new Error('此文件只有表头或空行，没有可导入的订单。')
  return rows
}
