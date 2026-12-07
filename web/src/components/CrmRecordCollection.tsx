import { serviceTime } from '../api/customerService.ts'
import './crmRecordCollection.css'

export type ManagementRecord = {id:string;recordId:string;type:string;customerId:string;customerName:string;title:string;note?:string;nextContactAt?:string;executorName?:string;occurredAt?:string;createdAt:string;status?:string}
type Section = 'orders'|'followups'|'activities'|'entitlements'|'plans'
const dateOnly = (value?:string) => value ? new Intl.DateTimeFormat('zh-CN',{timeZone:'Asia/Shanghai',dateStyle:'medium'}).format(new Date(value)) : '日期未记录'

export function CrmRecordCollection({section,rows,error,now,onCustomer,onDetail}:{section:Section;rows?:ManagementRecord[];error?:string;now:number;onCustomer:(row:ManagementRecord)=>void;onDetail:(row:ManagementRecord)=>void}) {
  if (!rows || !rows.length) return <div className="crm-record-empty" role={error?'alert':'status'}>{error||(!rows?'正在加载记录…':'暂无符合条件的记录')}</div>
  if (section==='orders'||section==='plans') return <div className="personnel-table-scroll"><table className="personnel-table crm-purpose-table"><thead><tr>
    <th>客户</th><th>{section==='orders'?'订单号':'联系时间'}</th><th>{section==='orders'?'商品信息':'联系内容'}</th><th>{section==='orders'?'下单时间':'执行员工'}</th>{section==='plans'&&<th>状态</th>}<th>操作</th>
  </tr></thead><tbody>{rows.map(row=><tr key={row.id}>
    <td><button className="text-button" onClick={()=>onCustomer(row)}>{row.customerName}</button></td>
    <td>{section==='orders'?(row.note||'未记录订单号'):serviceTime(row.occurredAt)}</td>
    <td><span className="crm-order-goods" title={row.title}>{row.title}</span></td>
    <td>{section==='orders'?serviceTime(row.occurredAt):(row.executorName||'未记录员工')}</td>
    {section==='plans'&&<td><span className={`crm-record-pill ${row.status==='PENDING'?'is-pending':''}`}>{row.status==='PENDING'?(row.occurredAt&&Date.parse(row.occurredAt)<now?'已逾期':'待处理'):row.status==='COMPLETED'?'已完成':'已取消'}</span></td>}
    <td><button className="text-button" onClick={()=>onDetail(row)}>查看详情</button></td>
  </tr>)}</tbody></table></div>
  return <div className={`crm-record-collection crm-record-collection-${section}`}>{rows.map(row=><article className="crm-reading-card" key={row.id}>
    <header><div className="crm-record-identity"><button className="text-button" onClick={()=>onCustomer(row)}>{row.customerName}</button>{section!=='entitlements'&&<span>执行员工：{row.executorName||'未记录'}</span>}</div>
      {section==='entitlements'?<span className={`crm-record-pill ${row.status==='ENABLED'?'is-enabled':'is-disabled'}`}>{row.status==='ENABLED'?'可使用':'已停用'}</span>:<time dateTime={row.occurredAt}>{section==='activities'?dateOnly(row.occurredAt):serviceTime(row.occurredAt)}</time>}
    </header>
    {section==='followups'?<p className="crm-followup-content">{row.title}</p>:<h3>{row.title}</h3>}
    {section==='followups'?<div className="crm-followup-outcome"><span>处理结果</span><p>{row.note||'未填写处理结果'}</p></div>:row.note&&<p className="crm-card-note">{row.note}</p>}
    <footer>{section==='followups'?<div><span>下次联系</span><strong>{row.nextContactAt?serviceTime(row.nextContactAt):'暂无安排'}</strong></div>:section==='entitlements'?<span>配置于 {dateOnly(row.createdAt)}</span>:<span>活动参与与服务记录</span>}
      <button className="button secondary" onClick={()=>onDetail(row)}>{section==='entitlements'?'查看使用记录':'查看详情'}</button>
    </footer>
  </article>)}</div>
}
