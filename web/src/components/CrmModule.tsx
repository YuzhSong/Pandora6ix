import './crmUi.css'
import './crmModule.css'
import './mallCrm.css'
import { CrmPeopleContext } from './CrmPeopleContext.ts'
import { useEffect, useMemo, useState } from 'react'
import type { OrgUnit, Person } from '../data/types.ts'
import { CrmMallOrdersPage } from './CrmMallOrdersPage.tsx'
import { CrmCustomersPage } from './CrmCustomersPage.tsx'
import { Icon } from './Icon.tsx'
import { crmNavigation } from '../data/crmNavigation.ts'

function currentView() { return location.hash === '#crm-orders' ? 'crm-orders' : 'crm-customers' }

export function CrmModule({ refreshKey, units, people, onPendingChange }: {
  refreshKey: object; units: OrgUnit[]; people: Person[]; onPendingChange: (pending: boolean) => void
}) {
  const [view, setView] = useState(currentView)
  const [revision, setRevision] = useState(0)
  const [pending, setPending] = useState(false)
  const refresh = useMemo(() => ({ refreshKey, revision }), [refreshKey, revision])
  useEffect(() => {
    function change() {
      if (pending && currentView() !== view) {
        if (location.hash !== `#${view}`) location.replace(`#${view}`)
        return
      }
      setView(currentView())
    }
    window.addEventListener('hashchange', change)
    return () => window.removeEventListener('hashchange', change)
  }, [pending, view])

  return <CrmPeopleContext.Provider value={{ people, units }}>
    <section className="crm-module" aria-label="客户管理">
      <aside className="crm-module-sidebar"><nav aria-label="客户模块导航">{crmNavigation.map(item =>
        <a key={item.id} href={`#${item.id}`} aria-current={view === item.id ? 'page' : undefined}
          onClick={event => { if (pending) event.preventDefault() }}>
          <Icon name={item.icon} size={19} /><span>{item.label}</span>
        </a>)}</nav></aside>
      <div className="crm-module-content">
        <div hidden={view !== 'crm-customers'}><CrmCustomersPage refreshKey={refresh} /></div>
        {view === 'crm-orders' && <div><CrmMallOrdersPage onPendingChange={value => { setPending(value); onPendingChange(value) }}
          onImported={() => setRevision(value => value + 1)} /></div>}
      </div>
    </section>
  </CrmPeopleContext.Provider>
}
