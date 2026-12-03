import { useState } from 'react'
import type { ReactNode } from 'react'

export function DepartmentGroup({ name, children }: { name: string; children: ReactNode }) {
  const [open, setOpen] = useState(false)
  return <details className="crm-department-group" onToggle={event => setOpen(event.currentTarget.open)}>
    <summary>{name}</summary>
    {open && children}
  </details>
}
