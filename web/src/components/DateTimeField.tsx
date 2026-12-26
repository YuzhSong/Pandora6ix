import { useEffect, useRef, useState } from 'react'
import { DatePicker } from './DateRangePicker.tsx'
import { Select } from './Select.tsx'
import './DateTimeField.css'

type Props = { label: string; name?: string; value?: string; defaultValue?: string; onChange?: (value: string) => void; required?: boolean; disabled?: boolean; min?: string; max?: string }
const hours = Array.from({length:24},(_,n)=>String(n).padStart(2,'0'))
const minutes = Array.from({length:60},(_,n)=>String(n).padStart(2,'0'))

/** A common form field: custom calendar/time controls, ordinary text constraint validation, and unchanged form values. */
export function DateField({label,name,value,defaultValue='',onChange,required,disabled,min,max,mode='date'}:Props & {mode?:'date'|'time'|'datetime'}) {
  const [draft,setDraft]=useState(defaultValue),[invalid,setInvalid]=useState(false)
  const selected=value ?? draft, input=useRef<HTMLInputElement>(null), container=useRef<HTMLDivElement>(null)
  const date=mode==='time'?'':selected.slice(0,10), time=mode==='date'?'':mode==='time'?selected:selected.slice(11)
  const [hour,minute]=time.split(':')
  const update=(next:string)=>{setDraft(next);setInvalid(false);onChange?.(next)}
  useEffect(()=>{input.current?.setCustomValidity(selected&&((min&&selected<min)||(max&&selected>max))?'所选日期超出允许范围':'')},[selected,min,max])
  function changeTime(part:'hour'|'minute',v:string){const next=part==='hour'?`${v}:${minute||'00'}`:`${hour||'00'}:${v}`;update(mode==='time'?next:`${date||new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai'}).format(new Date())}T${next}`)}
  return <div ref={container} className={`date-field ${mode==='datetime'?'date-time-field':''}`}>
    <input ref={input} className="date-field-value" aria-label={label} name={name} type="text" value={selected} onChange={()=>{}} required={required} disabled={disabled} tabIndex={-1} aria-invalid={invalid||undefined} onFocus={()=>container.current?.querySelector<HTMLButtonElement>('button')?.focus()} onInvalid={()=>setInvalid(true)}/>
    {mode!=='time'&&<DatePicker label={label} value={date} min={min?.slice(0,10)} max={max?.slice(0,10)} disabled={disabled} invalid={invalid} onChange={next=>update(next ? mode==='datetime'?`${next}T${time||'00:00'}`:next : '')}/>}
    {mode!=='date'&&<div className="time-field-controls"><Select label={`${label}小时`} disabled={disabled} value={hour||''} options={[{value:'',label:'时'},...hours.map(value=>({value,label:value}))]} onChange={v=>v?changeTime('hour',v):update('')}/><span>:</span><Select label={`${label}分钟`} disabled={disabled} value={minute||''} options={[{value:'',label:'分'},...minutes.map(value=>({value,label:value}))]} onChange={v=>v?changeTime('minute',v):update('')}/></div>}
    {invalid&&<small className="field-error" role="alert">{selected?'所选日期超出允许范围':`请选择${label}`}</small>}
  </div>
}
