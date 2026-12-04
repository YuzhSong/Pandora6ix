import { useState } from 'react'
import type { ReactNode } from 'react'
import type { OrgUnit } from '../data/types.ts'

function OrganizationGroup({ name, children, initiallyOpen = false }: { name: string; children: ReactNode; initiallyOpen?: boolean }) {
  const [open, setOpen] = useState(initiallyOpen)
  return <details className="crm-department-group" open={open} onToggle={event => setOpen(event.currentTarget.open)}>
    <summary>{name}</summary>
    {open && children}
  </details>
}

export function OrganizationGroups({ units, renderRecords }: { units: OrgUnit[]; renderRecords: (id: string) => ReactNode }) {
  const childrenByParent = new Map<string | null, OrgUnit[]>()
  for (const unit of units) {
    const siblings = childrenByParent.get(unit.parentId) ?? []
    siblings.push(unit)
    childrenByParent.set(unit.parentId, siblings)
  }
  for (const siblings of childrenByParent.values()) siblings.sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))

  function renderUnit(unit: OrgUnit) {
    const children = childrenByParent.get(unit.id) ?? []
    return <OrganizationGroup key={unit.id} name={unit.name} initiallyOpen={unit.kind === 'COMPANY'}>
      {children.length > 0 && <div className="crm-org-children">{children.map(renderUnit)}</div>}
      {children.length > 0 && <p className="crm-org-direct">直属记录</p>}
      {renderRecords(unit.id)}
    </OrganizationGroup>
  }

  return <>
    {childrenByParent.get(null)?.map(renderUnit)}
    <OrganizationGroup name="未分配组织">{renderRecords('unassigned')}</OrganizationGroup>
  </>
}
