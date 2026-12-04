import { useState } from 'react'
import type { PersonnelContractImport } from '../data/types.ts'
import { ContractFields, personnelContractImport } from './crm/ContractsPage.tsx'
import { CrmDialog } from './crm/shared.tsx'
import { errorMessage } from '../api/feedback.ts'

export function PersonnelContractDialog({ name, onClose, onSave }: {
  name: string; onClose: () => void; onSave: (contract: PersonnelContractImport) => void
}) {
  const [error, setError] = useState('')
  const [jobTitle, setJobTitle] = useState('')
  const [reading, setReading] = useState(false)
  return <CrmDialog title={name + '的已签合同'} onClose={onClose}>
    <form onSubmit={event => {
      event.preventDefault()
      if (reading) return
      try {
        const contract = personnelContractImport(new FormData(event.currentTarget))
        if (contract.fields.signerName !== name.trim()) throw new Error('合同签约人姓名须与本行人员一致，请核对。')
        onSave(contract)
      } catch (cause) { setError(errorMessage(cause)) }
    }}>
      <fieldset className="crm-fields"><ContractFields people={[]} creatingPerson
        personnelName={name} personnelJobTitle={jobTitle}
        onReadingChange={setReading}
        onPersonnelExtracted={values => { if (values.jobTitle) setJobTitle(previous => previous || values.jobTitle!) }} />
        <label>岗位名称<input value={jobTitle} maxLength={128} onChange={event => setJobTitle(event.target.value)} /></label>
      </fieldset>
      {error && <p className="error-message" role="alert">{error}</p>}
      <div className="dialog-footer">
        <button className="button secondary" type="button" onClick={onClose}>取消</button>
        <button className="button primary" disabled={reading}>{reading ? '正在读取合同…' : '确认本行合同'}</button>
      </div>
    </form>
  </CrmDialog>
}
