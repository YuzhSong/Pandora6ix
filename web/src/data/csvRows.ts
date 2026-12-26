export interface CsvRecord { cells: string[]; rowNumber: number }

export function csvRows(text: string): CsvRecord[] {
  const rows: CsvRecord[] = []
  let row: string[] = [], value = '', quoted = false, closed = false
  let lineNumber = 1, rowNumber = 1
  function finishRow() {
    if (row.some(cell => cell.trim())) rows.push({ cells: row, rowNumber })
    row = []
    rowNumber = lineNumber + 1
  }
  const source = text.replace(/^\ufeff/, '').replace(/\r\n/g, '\n').replace(/\r/g, '\n')
  for (let index = 0; index < source.length; index++) {
    const char = source[index]
    if (quoted) {
      if (char === '"') { if (source[index + 1] === '"') { value += '"'; index++ } else { quoted = false; closed = true } }
      else value += char
    } else if (char === '"') {
      if (value || closed) throw new Error(`第 ${rowNumber} 行：CSV 引号格式不正确，请使用模板并保存为 UTF-8 CSV。`)
      quoted = true
    } else if (char === ',' || char === '\n') {
      row.push(value); value = ''; closed = false
      if (char === '\n') finishRow()
    } else {
      if (closed) throw new Error(`第 ${rowNumber} 行：CSV 引号后只能是逗号或换行。`)
      value += char
    }
    if (char === '\n') lineNumber++
  }
  if (quoted) throw new Error(`第 ${rowNumber} 行：CSV 存在未闭合的引号。`)
  if (value || row.length || closed) { row.push(value); finishRow() }
  return rows
}
