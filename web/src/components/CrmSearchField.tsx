import { useEffect, useEffectEvent, useState } from 'react'
import { Icon } from './Icon.tsx'
import './crmSearchField.css'

export function CrmSearchField({value,query,onChange,onSearch,label,placeholder}:{value:string;query:string;onChange:(value:string)=>void;onSearch:(value:string)=>void;label:string;placeholder:string}) {
  const [composing,setComposing]=useState(false)
  const search=useEffectEvent(onSearch)
  useEffect(()=>{
    if(composing||value.trim()===query)return
    const timer=window.setTimeout(()=>search(value.trim()),300)
    return()=>window.clearTimeout(timer)
  },[value,query,composing])
  return <form className="crm-search" role="search" aria-label={label} onSubmit={event=>{event.preventDefault();if(!composing)onSearch(value.trim())}}>
    <Icon name="search" size={18}/><input aria-label={label} placeholder={placeholder} value={value} maxLength={128} onChange={event=>onChange(event.target.value)} onCompositionStart={()=>setComposing(true)} onCompositionEnd={()=>setComposing(false)}/>
    {(value||query)&&<button type="button" className="icon-button crm-search-clear" aria-label="清除搜索" onClick={()=>{onChange('');onSearch('')}}><Icon name="close" size={16}/></button>}
  </form>
}
