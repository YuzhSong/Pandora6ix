import './crmUi.css'
import { useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { customerImportRowErrors, importCustomers } from '../api/customerImport.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerImportBlankRows, customerImportDraftRow, customerImportMaxRows, customerSources, membershipStatuses, customerImportHeaders, customerImportTemplate, previewCustomerImport, customerImportMaxBytes, validateCustomerImportRows } from '../data/customerImport.ts'
import type { CustomerImportRecord } from '../data/customerImport.ts'
import type { Person } from '../data/types.ts'
import { Select } from './Select.tsx'
import { DateField } from './DateTimeField.tsx'
import { Icon } from './Icon.tsx'
import { downloadText } from './downloadText.ts'
import './customerImport.css'

export function CustomerImportPage({ onPendingChange }: { onPendingChange: (pending: boolean) => void; people: Person[] }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const pending = useRef(false)
  const [fileName,setFileName] = useState('')
  const [records,setRecords] = useState<CustomerImportRecord[]>(customerImportBlankRows)
  const [reading,setReading] = useState(false)
  const [busy,setBusy] = useState(false)
  const [error,setError] = useState('')
  const [serverErrors,setServerErrors] = useState(new Map<number,string>())
  const [receipt,setReceipt] = useState<Awaited<ReturnType<typeof importCustomers>> | null>(null)
  const [uncertain,setUncertain] = useState(false)
  const rows = validateCustomerImportRows(records)
  const commands = rows.flatMap(row => row.command ? [row.command] : [])
  const invalid = rows.some(row => row.error || serverErrors.has(row.rowNumber))
  const headers = customerImportHeaders
  function reset() { setRecords(customerImportBlankRows()); setFileName(''); setReceipt(null); setUncertain(false); setError(''); setServerErrors(new Map()) }
  const locked=busy || reading || !!receipt || uncertain
  function editRow(rowNumber:number,column:number,value:string){
    if(locked)return
    setRecords(previous=>previous.map(row=>row.rowNumber===rowNumber?{...row,columnMismatch:false,cells:row.cells.map((cell,index)=>index===column?value:column===7 && value==='false' && (index===6||index===8)?'':cell)}:row))
    setServerErrors(previous=>{const next=new Map(previous);next.delete(rowNumber);return next});setError('')
  }
  function addRow(){if(locked||records.length>=customerImportMaxRows)return;setRecords(previous=>[...previous,customerImportDraftRow(Math.max(1,...previous.map(row=>row.rowNumber))+1)])}
  function startBatch(){if(!receipt&&!uncertain&&records.some(row=>row.cells.some(cell=>cell.trim()))&&!window.confirm('开始新批次将清空当前未提交的客户资料，是否继续？'))return;reset()}
  async function selectFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0]; event.currentTarget.value = ''
    if (!file || pending.current || uncertain) return
    if (!/\.csv$/i.test(file.name) || file.size > customerImportMaxBytes) { setError('请选择不超过 1 MB 的客户资料 CSV 文件；商城订单请在客户详情的订单消费中导入。'); return }
    setReading(true); setError('')
    try {
      const bytes = await file.arrayBuffer()
      const next = previewCustomerImport(new TextDecoder('utf-8',{fatal:true}).decode(bytes))
      if(records.some(row=>row.cells.some(cell=>cell.trim()))&&!receipt&&!window.confirm('读取此文件将替换当前未提交的表格内容，是否继续？'))return
      reset(); setRecords(next); setFileName(file.name)
    } catch (cause) { setError(errorMessage(cause)) }
    finally { setReading(false) }
  }
  async function submit() {
    if (pending.current || reading || invalid || !commands.length || receipt || uncertain) return
    pending.current = true; setBusy(true); setError(''); onPendingChange(true)
    try { setReceipt(await importCustomers(commands)) }
    catch (cause) {
      const issues = customerImportRowErrors(cause)
      setServerErrors(issues)
      const first = rows.findIndex(row => issues.has(row.rowNumber))
      setError(first < 0 ? errorMessage(cause)
        : `第 ${fileName ? rows[first].rowNumber : first+1} 行${issues.get(rows[first].rowNumber)}未导入任何记录。`)
      if (cause instanceof ApiError && (cause.status === 0 || cause.status >= 500 || cause.code === 'INVALID_RESPONSE')) { setUncertain(true); setError('无法确认导入结果，请先在客户档案中核对后开始新批次。') }
    } finally { pending.current = false; setBusy(false); onPendingChange(false) }
  }
  return <section className="panel customer-import" aria-labelledby="customer-import-title">
    <div className="panel-heading"><h2 id="customer-import-title">批量导入客户</h2><a className="text-button customer-import-close" aria-label="关闭批量导入" href="#crm-customers" onClick={event=>{if(busy)event.preventDefault()}}><Icon name="close" size={22}/></a></div>
    <div className="customer-import-body">
      <div className="customer-import-actions customer-import-file-tools">
      <button className="button secondary" type="button" onClick={() => downloadText('客户档案导入模板.csv',customerImportTemplate(),'text/csv;charset=utf-8')}>下载 CSV 模板</button>
      <input ref={fileInput} type="file" accept=".csv" hidden onChange={event => void selectFile(event)} />
      <button className="button secondary" type="button" disabled={busy || reading || uncertain} onClick={() => fileInput.current?.click()}>导入 CSV 文件</button>
      </div>
      {fileName && <p>{fileName} · {records.length} 位客户</p>}
      {reading && <p role="status">正在读取文件…</p>}{error && <p className="error-message" role="alert">{error}</p>}
      <div className="customer-import-table customer-profile-entry" role="region" aria-label="批量填写客户资料" tabIndex={0}><table><thead><tr><th scope="col">行</th>{headers.map((label,index)=><th key={label} scope="col">{label}{(index<2||index===4)?' *':''}</th>)}<th scope="col">操作</th></tr></thead><tbody>
        {rows.map((row,index)=><tr key={row.generatedSourceId}>
          <th scope="row">{fileName ? row.rowNumber : index+1}</th>
          {headers.map((label,column)=><td key={label} className={column===8?'customer-import-date':undefined}>
            {column===1||column===7?<Select label={`第${index+1}行${label}`} value={row.cells[column]||''} disabled={locked} options={[...(column===7?[]:[{value:'',label:'请选择'}]),...Object.entries(column===1?customerSources:membershipStatuses).map(([value,label])=>({value,label}))]} onChange={value=>editRow(row.rowNumber,column,value)}/>
              :(column===6||column===8)&&(row.cells[7]==='false'||row.cells[7]==='否')?null:column===8?<DateField label={`第${index+1}行${label}`} value={row.cells[column]||''} disabled={locked} onChange={value=>editRow(row.rowNumber,column,value)}/>
              :<input aria-label={`第${index+1}行${label}`} aria-describedby={row.error||serverErrors.has(row.rowNumber)?`customer-row-error-${row.rowNumber}`:undefined} value={row.cells[column]||''} disabled={locked} maxLength={column===5?254:column===4?32:128} placeholder={column===2?'留空自动生成':undefined} onChange={event=>editRow(row.rowNumber,column,event.target.value)}/>}
          </td>)}
          <td><button className="text-button" type="button" disabled={locked} aria-label={`删除第${index+1}行客户`} onClick={()=>{setRecords(previous=>previous.filter(record=>record.rowNumber!==row.rowNumber));setServerErrors(previous=>{const next=new Map(previous);next.delete(row.rowNumber);return next})}}>删除</button>
            {row.error||serverErrors.get(row.rowNumber)?<small role="alert" id={`customer-row-error-${row.rowNumber}`} className="customer-import-invalid">{row.error||serverErrors.get(row.rowNumber)}</small>:null}
          </td>
        </tr>)}
      </tbody></table></div>
      <div className="customer-import-actions customer-import-row-tools"><button className="button secondary" type="button" disabled={locked||records.length>=customerImportMaxRows} onClick={addRow}>添加一行</button><span role="status">{receipt ? `已导入 ${receipt.importedCount} 位客户` : uncertain ? '结果待核对' : commands.length||invalid ? `${commands.length} 位待导入${invalid ? '，请修正错误' : ''}` : ''}</span></div>
    </div>
    <footer className="customer-import-footer"><div className="customer-import-actions">{(receipt||uncertain||records.some(row=>row.cells.some(cell=>cell.trim())))&&<button className="button secondary" type="button" disabled={busy || reading} onClick={startBatch}>开始新批次</button>}</div>
      <div className="customer-import-actions"><a className="button secondary" href="#crm-customers" onClick={event=>{if(busy)event.preventDefault()}}>关闭</a>{receipt ? <a className="button primary" href="#crm-customers">查看客户档案</a> : <button className="button primary" type="button" disabled={busy || reading || invalid || !commands.length || uncertain} onClick={()=>void submit()}>{busy ? '正在导入…' : '确认批量导入'}</button>}</div>
    </footer>
  </section>
}
