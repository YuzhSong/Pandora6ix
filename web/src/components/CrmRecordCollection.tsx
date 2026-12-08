import { serviceTime } from '../api/customerService.ts'
import { groupActivityRecords, groupCustomerRecords, groupContactPlans } from '../data/crmRecordGroups.ts'
import { Icon } from './Icon.tsx'
import './crmRecordCollection.css'

export type ManagementRecord = {id:string;recordId:string;type:string;customerId:string;customerName:string;title:string;note?:string;nextContactAt?:string;executorName?:string;occurredAt?:string;createdAt:string;status?:string}
type Section = 'orders'|'followups'|'activities'|'entitlements'|'plans'
const dateOnly = (value?:string) => value ? new Intl.DateTimeFormat('zh-CN',{timeZone:'Asia/Shanghai',dateStyle:'medium'}).format(new Date(value)) : '日期未记录'

export function CrmRecordCollection({section,rows,error,now,onCustomer,onDetail}:{section:Section;rows?:ManagementRecord[];error?:string;now:number;onCustomer:(row:ManagementRecord)=>void;onDetail:(row:ManagementRecord)=>void}) {
  if (!rows || !rows.length) return <div className="crm-record-empty" role={error?'alert':'status'}>{error||(!rows?'正在加载记录…':'暂无符合条件的记录')}</div>
  if(section==='plans')return <div className="crm-plan-board">{groupContactPlans(rows,now).map(group=><section className={`crm-plan-column crm-plan-${group.id}`} key={group.id}>
    <header><h3>{group.title}</h3><span>本页 {group.items.length} 项</span></header><div className="crm-plan-column-items">{group.items.length?group.items.map(row=><article className="crm-plan-card" key={row.id}>
      <time dateTime={row.occurredAt}>{serviceTime(row.occurredAt)}</time><button className="text-button crm-plan-customer" onClick={()=>onCustomer(row)}>{row.customerName}</button><p>{row.title}</p><div className="crm-plan-executor">执行员工：{row.executorName||'未记录'}</div>
      <footer><span className="crm-record-pill">{row.status==='COMPLETED'?'已完成':row.status==='CANCELLED'?'已取消':group.id==='overdue'?'已逾期':'待联系'}</span><button className="text-button" onClick={()=>onDetail(row)}>查看安排</button></footer>
    </article>):<p className="crm-plan-empty">暂无{group.title}安排</p>}</div>
  </section>)}</div>
  if(section==='activities')return <div className="crm-activity-agenda">{groupActivityRecords(rows).map(group=><section className="crm-activity-date-group" key={group.date}>
    <header className="crm-activity-date"><Icon name="tasks" size={18}/><h3>{group.date?dateOnly(`${group.date}T00:00:00+08:00`):'日期未记录'}</h3></header>
    <div className="crm-activity-items">{group.items.map(row=><article className="crm-activity-item" key={row.id}>
      <div className="crm-activity-main"><h4>{row.title}</h4><div className="crm-activity-participants"><span>参与客户<button className="text-button" onClick={()=>onCustomer(row)}>{row.customerName}</button></span><span>执行员工<strong>{row.executorName||'未记录'}</strong></span></div>{row.note&&<p>{row.note}</p>}</div>
      <button className="button secondary" onClick={()=>onDetail(row)}>查看活动详情</button>
    </article>)}</div>
  </section>)}</div>
  if(section==='entitlements')return <div className="crm-customer-benefits">{groupCustomerRecords(rows).map(group=><section className="crm-benefit-customer" key={group.id}>
    <header className="crm-benefit-customer-head"><div><Icon name="people" size={20}/><button className="text-button" onClick={()=>onCustomer(group.items[0])}>{group.name}</button></div><button className="text-button" onClick={()=>onCustomer(group.items[0])}>查看客户资料</button></header>
    <div className="crm-benefit-items">{group.items.map(row=><article className="crm-benefit-item" key={row.id}>
      <div className="crm-benefit-main"><div className="crm-benefit-title"><h3>{row.title}</h3><span className={`crm-record-pill ${row.status==='ENABLED'?'is-enabled':'is-disabled'}`}>{row.status==='ENABLED'?'可使用':'已停用'}</span></div>{row.note&&<p>{row.note}</p>}<span className="crm-benefit-configured">配置日期 {dateOnly(row.createdAt)}</span></div>
      <button className="button secondary" onClick={()=>onDetail(row)}>查看使用记录</button>
    </article>)}</div>
  </section>)}</div>
  if (section==='orders') return <div className="personnel-table-scroll"><table className="personnel-table crm-purpose-table"><thead><tr>
    <th>客户</th><th>订单号</th><th>商品信息</th><th>下单时间</th><th>操作</th>
  </tr></thead><tbody>{rows.map(row=><tr key={row.id}>
    <td><button className="text-button" onClick={()=>onCustomer(row)}>{row.customerName}</button></td>
    <td>{row.note||'未记录订单号'}</td>
    <td><span className="crm-order-goods" title={row.title}>{row.title}</span></td>
    <td>{serviceTime(row.occurredAt)}</td>
    <td><button className="text-button" onClick={()=>onDetail(row)}>查看详情</button></td>
  </tr>)}</tbody></table></div>
  return <div className={`crm-record-collection crm-record-collection-${section}`}>{rows.map(row=><article className="crm-reading-card" key={row.id}>
    <header><div className="crm-record-identity"><button className="text-button" onClick={()=>onCustomer(row)}>{row.customerName}</button><span>执行员工：{row.executorName||'未记录'}</span></div>
      <time dateTime={row.occurredAt}>{serviceTime(row.occurredAt)}</time>
    </header>
    {section==='followups'?<p className="crm-followup-content">{row.title}</p>:<h3>{row.title}</h3>}
    {section==='followups'?<div className="crm-followup-outcome"><span>处理结果</span><p>{row.note||'未填写处理结果'}</p></div>:row.note&&<p className="crm-card-note">{row.note}</p>}
    <footer><div><span>下次联系</span><strong>{row.nextContactAt?serviceTime(row.nextContactAt):'暂无安排'}</strong></div>
      <button className="button secondary" onClick={()=>onDetail(row)}>查看详情</button>
    </footer>
  </article>)}</div>
}
