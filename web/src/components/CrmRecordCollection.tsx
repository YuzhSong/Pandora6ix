import { serviceTime } from '../api/customerService.ts'
import './crmRelationshipDesk.css'

export type ManagementRecord = {
  id: string
  recordId: string
  type: string
  customerId: string
  customerName: string
  title: string
  note?: string
  nextContactAt?: string
  executorName?: string
  occurredAt?: string
  createdAt: string
  status?: string
}

type Section = 'orders' | 'followups' | 'plans'

export function CrmRecordCollection({ section, rows, error, now, onCustomer, onDetail }: {
  section: Section; rows?: ManagementRecord[]; error?: string; now: number
  onCustomer: (row: ManagementRecord) => void; onDetail: (row: ManagementRecord) => void
}) {
  if (!rows?.length) return <div className="crm-record-empty" role={error ? 'alert' : 'status'}>{error || (rows ? '暂无符合条件的记录' : '正在加载记录…')}</div>

  const headings = {
    plans: ['客户', '联系内容', '联系时间', '执行员工', '状态', '操作'],
    orders: ['客户', '订单号', '商品信息', '下单时间', '操作'],
    followups: ['客户', '跟进内容', '跟进时间', '执行员工', '下次联系', '操作'],
  }[section]

  return <div className="personnel-table-scroll crm-desk-table"><table className="personnel-table" aria-label={section === 'plans' ? '线下联系结果' : section === 'orders' ? '商城订单' : '客户跟进记录'}>
    <thead><tr>{headings.map(heading => <th key={heading} scope="col">{heading}</th>)}</tr></thead>
    <tbody>{rows.map(row => <tr key={row.id}>
      <td><button className="text-button" onClick={() => onCustomer(row)}>{row.customerName}</button></td>
      {section === 'orders' && <td>{row.note || '未记录'}</td>}
      <td>{row.title}</td><td>{serviceTime(row.occurredAt)}</td>
      {section !== 'orders' && <td>{row.executorName || '未记录'}</td>}
      {section === 'plans' && <td>
        {row.status === 'COMPLETED' ? '已完成' : row.status === 'CANCELLED' ? '已取消' : row.occurredAt && Date.parse(row.occurredAt) < now ? '已逾期' : '待联系'}
      </td>}
      {section === 'followups' && <td>{row.nextContactAt ? serviceTime(row.nextContactAt) : '暂无安排'}</td>}
      <td><button className="text-button" onClick={() => onDetail(row)}>查看详情</button></td>
    </tr>)}</tbody>
  </table></div>
}
