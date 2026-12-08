import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'

// Retire the former employee-Web URL while preserving other query parameters.
const entryUrl = new URL(location.href)
if (entryUrl.searchParams.get('service') === 'customers') {
  entryUrl.searchParams.delete('service')
  history.replaceState(null, '', entryUrl.pathname + entryUrl.search + entryUrl.hash)
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
