import { useId, useState } from 'react'
import { organizationHierarchy } from '../data/organizationHierarchy.ts'
import type { OrgUnit } from '../data/types.ts'
import { Icon } from './Icon.tsx'

type Nodes = ReturnType<typeof organizationHierarchy>

export function OrganizationTree({ units, selection, onSelect, count }: {
  units: OrgUnit[]
  selection: string
  onSelect: (id: string) => void
  count: (id: string) => number
}) {
  const prefix = useId()
  const [collapsed, setCollapsed] = useState<string[]>([])
  function render(nodes: Nodes) {
    return <ul className="directory-tree">{nodes.map(({ unit, children }) => {
      const open = !collapsed.includes(unit.id)
      const branchId = prefix + '-' + unit.id
      return <li key={unit.id}>
        <div className="directory-node">
          {children.length > 0 ? <button className="directory-tree-toggle icon-button" type="button"
            aria-label={(open ? '折叠' : '展开') + unit.name} aria-expanded={open} aria-controls={branchId}
            onClick={() => setCollapsed(current => open ? [...current, unit.id] : current.filter(id => id !== unit.id))}>
            <Icon name="chevron" size={15} />
          </button> : <span className="directory-tree-spacer" aria-hidden="true" />}
          <button className="directory-tree-choice" type="button" aria-pressed={unit.id === selection}
            title={unit.name} onClick={() => onSelect(unit.id)}>
            <Icon name={unit.kind === 'COMPANY' ? 'enterprise' : 'organization'} size={16} />
            <span className="directory-node-name">{unit.name}</span>
            <span className="directory-node-count" aria-label={`${count(unit.id)} 人`}>{count(unit.id)}</span>
          </button>
        </div>
        {children.length > 0 && <div id={branchId} hidden={!open}>{render(children)}</div>}
      </li>
    })}</ul>
  }
  return <div className="directory-tree-root">{render(organizationHierarchy(units))}</div>
}
