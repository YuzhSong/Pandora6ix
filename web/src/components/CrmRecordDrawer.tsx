import { useEffect, useRef } from 'react'
import type { ServiceRecord } from '../api/customerService.ts'
import { serviceMethods, serviceTime } from '../api/customerService.ts'
import type { ManagementRecord } from './CrmRecordCollection.tsx'
import { UsesSection } from './CustomerWorkspace.tsx'
import { Icon } from './Icon.tsx'
import './crmRecordDrawer.css'

export function CrmRecordDrawer({record,detail,error,revision,onClose,onCustomer,onRetry}:{record:ManagementRecord;detail?:ServiceRecord;error?:string;revision:number;onClose:()=>void;onCustomer:()=>void;onRetry:()=>void}) {
  const dialog=useRef<HTMLDialogElement>(null)
  useEffect(()=>{const element=dialog.current;element?.showModal();return()=>element?.close()},[])
  const title=record.type==='FOLLOWUP'?'跟进详情':record.type==='ACTIVITY'?'活动服务详情':'会员权益详情'
  return <dialog ref={dialog} className="crm-record-drawer service-workspace" aria-labelledby="crm-record-drawer-title" onCancel={event=>{event.preventDefault();onClose()}}>
    <header className="crm-drawer-head"><div><span>{record.customerName}</span><h2 id="crm-record-drawer-title">{title}</h2></div><button className="icon-button" aria-label="关闭记录详情" onClick={onClose}><Icon name="close"/></button></header>
    <div className="crm-drawer-body">{!detail?<div className="service-state" role={error?'alert':'status'}>{error||'正在加载记录…'}{error&&<button className="button secondary" onClick={onRetry}>重新加载</button>}</div>:<>
      {record.type==='FOLLOWUP'?<>
        <section className="crm-drawer-section"><h3>跟进内容</h3><p>{detail.content||'未填写'}</p></section>
        <section className="crm-drawer-section"><h3>客户反馈</h3><p>{detail.feedback||'未填写客户反馈'}</p></section>
        <section className="crm-drawer-section"><h3>处理结果</h3><p>{detail.outcome||'未填写处理结果'}</p></section>
        <section className="crm-drawer-section"><h3>联系信息</h3><dl className="crm-drawer-facts"><div><dt>实际跟进时间</dt><dd>{serviceTime(detail.occurredAt)}</dd></div><div><dt>跟进方式</dt><dd>{serviceMethods[detail.method||'']||detail.method||'未记录'}</dd></div><div><dt>下次联系</dt><dd>{detail.nextContactAt?serviceTime(detail.nextContactAt):'暂无安排'}</dd></div><div><dt>执行员工</dt><dd>{detail.executorName||'未记录'}</dd></div></dl></section>
      </>:record.type==='ACTIVITY'?<>
        <section className="crm-drawer-section"><h3>{detail.title||record.title}</h3><p>{detail.note||'未填写活动说明'}</p></section>
        <section className="crm-drawer-section"><h3>活动信息</h3><dl className="crm-drawer-facts"><div><dt>发生日期</dt><dd>{detail.occurredOn||'未记录'}</dd></div><div><dt>活动类型</dt><dd>{({VISIT:'参访',SALON:'沙龙',SERVICE:'客户服务',OTHER:'其他'} as Record<string,string>)[detail.activityType||'']||detail.activityType||'未记录'}</dd></div><div><dt>执行员工</dt><dd>{detail.executorName||'未记录'}</dd></div></dl></section>
      </>:<>
        <section className="crm-drawer-section"><div className="crm-drawer-section-heading"><h3>{detail.title||record.title}</h3><span className={`crm-record-pill ${detail.enabled===false?'is-disabled':'is-enabled'}`}>{detail.enabled===false?'已停用':'可使用'}</span></div><p>{detail.note||'未填写权益说明'}</p><dl className="crm-drawer-facts"><div><dt>类别</dt><dd>{detail.kind==='SERVICE'?'服务项目':'会员权益'}</dd></div></dl></section>
        <section className="crm-drawer-section crm-drawer-uses"><h3>使用记录</h3><UsesSection id={record.customerId} entitlementId={record.recordId} revision={revision}/></section>
      </>}
      <section className="crm-drawer-section crm-drawer-audit"><h3>记录信息</h3><dl className="crm-drawer-facts"><div><dt>录入时间</dt><dd>{serviceTime(detail.createdAt)}</dd></div>{detail.recorderName&&<div><dt>录入人员</dt><dd>{detail.recorderName}</dd></div>}</dl></section>
    </>}</div>
    <footer className="crm-drawer-footer"><button className="button secondary" onClick={onClose}>返回列表</button><button className="button primary" onClick={onCustomer}>查看客户资料</button></footer>
  </dialog>
}
