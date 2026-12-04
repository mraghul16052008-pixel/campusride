import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { startAppearance } from '../features/appearance/appearance'
import { BetaApp } from './BetaApp'
import { createFixtureFetch } from './fixtureFetch'
import '../styles/index.css'

// This entry has no native fetch fallback and does not initialize the real AuthProvider.
window.fetch = createFixtureFetch(window.location.origin)
document.addEventListener('submit', event => event.preventDefault(), true)

const stopAppearance = startAppearance()
import.meta.hot?.dispose(stopAppearance)

createRoot(document.getElementById('root')!).render(<StrictMode><BetaApp /></StrictMode>)
