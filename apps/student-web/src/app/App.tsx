import { useEffect } from 'react'
import { applyReducedMotion, readReducedMotion } from '../features/settings/motionPreference'
import { RouterProvider } from 'react-router-dom'
import { router } from './router'
export default function App() { useEffect(() => { applyReducedMotion(readReducedMotion()) }, []); return <RouterProvider router={router}/> }
