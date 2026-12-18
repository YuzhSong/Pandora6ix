import './crmUi.css'
import { CrmPeopleContext } from './CrmPeopleContext.ts'
import { useEffect, useMemo, useState } from 'react'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmManagementRecords } from './CrmManagementRecords.tsx'
import { CrmCustomersPage } from './CrmCustomersPage.tsx'
import { Icon } from './Icon.tsx'
import { crmNavigation } from '../data/crmNavigation.ts'
import './crmModule.css'

function currentView(){return crmNavigation.some(item=>item.id===location.hash.slice(1))?location.hash.slice(1):'crm-customers'}
export function CrmModule({refreshKey,units,people}:{refreshKey:object;units:OrgUnit[];people:Person[]}){
  const [view,setView]=useState(currentView),[revision,setRevision]=useState(0)
  const refresh=useMemo(()=>({refreshKey,revision}),[refreshKey,revision])
  useEffect(()=>{const change=()=>setView(currentView());window.addEventListener('hashchange',change);return()=>window.removeEventListener('hashchange',change)},[])

  return <CrmPeopleContext.Provider value={{people,units}}><section className="crm-module" aria-label="客户管理"><aside className="crm-module-sidebar"><nav aria-label="客户模块导航">{crmNavigation.map(item=><a key={item.id} href={`#${item.id}`} aria-current={view===item.id?'page':undefined}><Icon name={item.icon} size={19}/><span>{item.label}</span></a>)}</nav><button className="text-button crm-module-refresh" onClick={()=>setRevision(v=>v+1)}><Icon name="refresh" size={16}/>刷新数据</button></aside><div className="crm-module-content">
    <div hidden={view!=='crm-customers'}><CrmCustomersPage refreshKey={refresh} units={units} people={people}/></div>
    {crmNavigation.filter(item=>item.section).map(item=><div key={item.id} hidden={view!==item.id}><CrmManagementRecords active={view===item.id} section={item.section!} title={item.label} revision={revision} people={people}/></div>)}

  </div></section></CrmPeopleContext.Provider>
}
