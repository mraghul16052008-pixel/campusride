import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App'
import { AuthProvider } from '../features/auth/AuthProvider'
import { startAppearance } from '../features/appearance/appearance'
import '../styles/index.css'

const stopAppearance = startAppearance()
import.meta.hot?.dispose(stopAppearance)

ReactDOM.createRoot(document.getElementById('root')!).render(<React.StrictMode><AuthProvider><App /></AuthProvider></React.StrictMode>)
