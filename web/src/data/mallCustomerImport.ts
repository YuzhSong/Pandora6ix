import { customerImportDraftRow } from './customerImport.ts'
import type { CustomerImportRecord } from './customerImport.ts'
import { csvRows } from './csvRows.ts'

export const mallHeaders = ['序号', '用户名称', '会员到期日', '会员备注', '会员权益已省金额', '活动参与次数', '未中奖次数', '订单编号', '收货人', '手机号', '收货地址', '交易单号', '快递公司', '快递单号', '商品信息', '订单金额', '实付金额', '订单状态', '下单时间', '支付状态'] as const

export const retainedCustomerHeaders = ['来源', '会员编号', '是否为会员', '邮箱'] as const

const readableCustomerHeaders = [...retainedCustomerHeaders, '会员等级']

export async function readMallCsv(text: string) {
  const [header, ...rows] = csvRows(text)
  const columns = header?.cells.map(value => value.trim()) ?? []
  if (!mallHeaders.every((label,index) => columns[index] === label) || new Set(columns).size !== columns.length || columns.some(label => ![...mallHeaders,...readableCustomerHeaders].includes(label as typeof mallHeaders[number]))) throw new Error('请使用商城会员与订单模板表头。')
  return groupMallRows(rows.map(row => {
    if (row.cells.length !== columns.length) throw new Error(`第 ${row.rowNumber} 行列数与表头不一致。`)
    return { rowNumber: row.rowNumber, values: row.cells.slice(0,20), extras: Object.fromEntries(readableCustomerHeaders.map(label => [label,row.cells[columns.indexOf(label)] ?? ''])) }
  }))
}

export async function groupMallRows(rows: { rowNumber: number; values: string[]; extras?: Record<string,string> }[]): Promise<CustomerImportRecord[]> {
  const groups = new Map<string, CustomerImportRecord>()
  const orders = new Map<string, string>()
  for (const row of rows) {
    if (!row.values.slice(1).some(value => value.trim())) continue
    const values = row.values.map(value => value.trim())
    const name = values[1], phone = values[9], order = values[7]
    if (!name) throw new Error(`第 ${row.rowNumber} 行缺少用户名称。`)
    const extra = row.extras ?? {}
    const key = JSON.stringify([name, phone, extra['来源'] || '线上商城'])
    if (order) {
      const fingerprint = JSON.stringify(values.slice(1))
      if (orders.has(order)) {
        if (orders.get(order) !== fingerprint) throw new Error(`第 ${row.rowNumber} 行订单编号重复且内容冲突。`)
        continue
      }
      orders.set(order, fingerprint)
    }
    let record = groups.get(key)
    if (!record) {
      const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(key))
      const sourceId = 'MALL-' + Array.from(new Uint8Array(hash), byte => byte.toString(16).padStart(2, '0')).join('').toUpperCase()
      record = { ...customerImportDraftRow(row.rowNumber, [name, extra['来源'] || '线上商城', sourceId, values[8], phone, extra['邮箱'] || '', extra['会员编号'] || '', extra['是否为会员'] || ((extra['会员等级'] || extra['会员编号'] || values[2]) ? '是' : '否'), values[2]]), mallRecords: [] }
      groups.set(key, record)
    } else if (!phone) {
      throw new Error(`第 ${row.rowNumber} 行同名会员缺少手机号，无法安全合并，请先补齐或拆分核对。`)
    } else if (record.cells[8] !== values[2]) {
      throw new Error(`第 ${row.rowNumber} 行同一会员的到期日不一致，请核对。`)
    }
    record.mallRecords!.push(Object.fromEntries(mallHeaders.map((header, index) => [header, values[index] ?? ''])))
    if (record.mallRecords!.length > 100) throw new Error(`会员 ${name} 超过 100 条订单，请拆分。`)
  }
  if (!groups.size) throw new Error('表格只有模板或空行，没有可导入的会员资料。')
  if (groups.size > 100) throw new Error('每批最多导入 100 位客户，请拆分文件。')
  return [...groups.values()]
}

export async function readMallWorkbook(data: ArrayBuffer): Promise<CustomerImportRecord[]> {
  const { default: ExcelJS } = await import('exceljs')
  const workbook = new ExcelJS.Workbook()
  await workbook.xlsx.load(data)
  const sheets = workbook.worksheets.filter(sheet => mallHeaders.every((header, index) => sheet.getRow(1).getCell(index + 1).text.trim() === header))
  if (sheets.length !== 1) throw new Error('请使用甲方商城模板，文件须包含一个表头匹配的工作表。')
  const rows: { rowNumber: number; values: string[]; extras: Record<string,string> }[] = []
  const sheet = sheets[0]
  sheet.getRow(1).eachCell(cell => {
    if (cell.text.trim() === '客户类型') throw new Error('请使用新版商城个人客户模板。')
  })
  if (sheet.rowCount > 10001) throw new Error('表格超过 10000 行，请拆分文件。')
  sheet.eachRow((row, rowNumber) => {
    if (rowNumber === 1) return
    const values = mallHeaders.map((_, index) => {
      const cell = row.getCell(index + 1)
      const value = cell.value
      if (cell.type === ExcelJS.ValueType.Formula || cell.type === ExcelJS.ValueType.Error) throw new Error(`第 ${rowNumber} 行包含公式或错误，请先另存为纯值。`)
      if (value instanceof Date) return index === 2 ? value.toISOString().slice(0, 10) : value.toISOString().replace('T', ' ').replace('.000Z', '')
      if ([7, 9, 11, 13].includes(index) && typeof value === 'number' && !Number.isSafeInteger(value)) throw new Error(`第 ${rowNumber} 行编号精度已丢失，请将编号列设为文本后重新导出。`)
      return cell.text.trim()
    })
    const extras = Object.fromEntries(readableCustomerHeaders.map(label => {
      const index = sheet.getRow(1).values as unknown[]
      const column = index.findIndex(value => value === label)
      const cell = column > 0 ? row.getCell(column) : null
      if (cell?.type === ExcelJS.ValueType.Formula || cell?.type === ExcelJS.ValueType.Error) throw new Error(`第 ${rowNumber} 行包含公式或错误，请先另存为纯值。`)
      return [label,cell?.text.trim() ?? '']
    }))
    rows.push({ rowNumber, values, extras })
  })
  return groupMallRows(rows)
}
export function appendMallOrders(existing: Record<string,string>[], incoming: Record<string,string>[]) {
  const orderFields=['订单编号','收货人','手机号','收货地址','交易单号','快递公司','快递单号','商品信息','订单金额','实付金额','订单状态','下单时间','支付状态']
  const fingerprint=(record:Record<string,string>)=>JSON.stringify(orderFields.map(key=>(record[key]??'').trim()))
  const byNumber=new Map<string,Record<string,string>>()
  for(const record of existing) if(record['订单编号']) byNumber.set(record['订单编号'].trim(),record)
  const additions:Record<string,string>[]=[]
  for(const record of incoming){
    const number=record['订单编号']?.trim()
    if(!number) throw new Error('订单编号不能为空；只有会员资料、没有订单编号的行不能作为购买记录导入。')
    const previous=byNumber.get(number)
    if(previous){if(fingerprint(previous)!==fingerprint(record))throw new Error(`订单 ${number} 已存在且内容不同，请人工核对，不会覆盖原订单。`);continue}
    byNumber.set(number,record);additions.push(record)
  }
  if(existing.length+additions.length>100)throw new Error('该客户订单资料超过当前支持的 100 条上限，请勿拆批绕过限制。')
  return {records:[...existing,...additions],added:additions.length,skipped:incoming.length-additions.length}
}
