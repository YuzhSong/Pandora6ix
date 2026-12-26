import { createContext, useContext } from 'react'
import type { Person, OrgUnit } from '../data/types.ts'
import { employeeOptionLabel } from '../data/personnelDisplay.ts'
export const CrmPeopleContext=createContext<{people:Person[];units:OrgUnit[]}>({people:[],units:[]})
export function useEmployeeLabel(){const directory=useContext(CrmPeopleContext);return (person:{id:string;displayName:string;loginName?:string})=>{
 const current=directory.people.find(p=>p.id===person.id)
 return current?employeeOptionLabel(directory,current):`组织未记录 · ${person.displayName} · ${person.loginName||'账号未记录'}`
}}
