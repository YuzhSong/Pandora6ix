import './crmUi.css'
import { CrmPeopleContext } from './CrmPeopleContext.ts'
import { useCallback, useEffect, useMemo, useState } from 'react'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmRelationshipDesk } from './CrmRelationshipDesk.tsx'
import { CrmManagementRecords } from './CrmManagementRecords.tsx'
import { CrmCustomersPage } from './CrmCustomersPage.tsx'
import { CustomerImportPage } from './CustomerImportPage.tsx'
import { Icon } from './Icon.tsx'
import { crmNavigation } from '../data/crmNavigation.ts'
import './crmModule.css'

function currentView(){return crmNavigation.some(item=>item.id===location.hash.slice(1))?location.hash.slice(1):'crm-customers'}
export function CrmModule({refreshKey,units,people,onPendingChange}:{refreshKey:object;units:OrgUnit[];people:Person[];onPendingChange:(pending:boolean)=>void}){
  const [view,setView]=useState(currentView),[revision,setRevision]=useState(0),[dirty,setDirty]=useState(false),[pending,setPending]=useState(false)
  function markPending(value:boolean){setPending(value);onPendingChange(value)}
  const discard=useCallback(()=>{if(pending)return false;if(dirty&&!window.confirm('有未保存的记录，确定放弃吗？'))return false;setDirty(false);return true},[pending,dirty])
  const refresh=useMemo(()=>({refreshKey,revision}),[refreshKey,revision])
  useEffect(()=>{const change=()=>{const next=currentView();if(next!==view&&!discard()){location.replace(`#${view}`);return}setView(next)};window.addEventListener('hashchange',change);return()=>window.removeEventListener('hashchange',change)},[view,discard])

  return <CrmPeopleContext.Provider value={{people,units}}><section className="crm-module" aria-label="客户管理"><aside className="crm-module-sidebar"><nav aria-label="客户模块导航">{crmNavigation.map(item=><a key={item.id} href={`#${item.id}`} onClick={event=>{if(!discard())event.preventDefault()}} aria-current={view===item.id?'page':undefined}><Icon name={item.icon} size={19}/><span>{item.label}</span></a>)}</nav><button className="text-button crm-module-refresh" disabled={pending} onClick={()=>{if(discard())setRevision(v=>v+1)}}><Icon name="refresh" size={16}/>刷新数据</button></aside><div className="crm-module-content">
    <div hidden={view!=='crm-customers'}><CrmCustomersPage refreshKey={refresh} units={units} people={people}/></div>
    <div hidden={view!=='customer-import'}><CustomerImportPage people={people} onPendingChange={markPending}/></div>
    <div hidden={view!=='crm-activities'}><CrmRelationshipDesk active={view==='crm-activities'} mode="activities" revision={revision}/></div>
    <div hidden={view!=='crm-entitlements'}><CrmRelationshipDesk active={view==='crm-entitlements'} mode="awards" revision={revision}/></div>
    {crmNavigation.filter(item=>item.section).map(item=><div key={item.id} hidden={view!==item.id}><CrmManagementRecords active={view===item.id} section={item.section!} title={item.label} revision={revision} people={people}/></div>)}

  </div></section></CrmPeopleContext.Provider>
}
