import { useSyncExternalStore } from 'react'

const storageKey = 'campusride.appearance'
const systemQuery = '(prefers-color-scheme: dark)'

export type Appearance = 'light' | 'dark' | 'system'

const listeners = new Set<() => void>()

function getAppearance(): Appearance {
  const { appearance } = document.documentElement.dataset
  return appearance === 'light' || appearance === 'dark' ? appearance : 'system'
}

function applyAppearance(preference: Appearance, systemDark: boolean) {
  const root = document.documentElement
  root.dataset.appearance = preference
  root.dataset.theme = preference === 'system' ? (systemDark ? 'dark' : 'light') : preference
}

export function startAppearance() {
  const media = window.matchMedia?.(systemQuery)
  applyAppearance(getAppearance(), media?.matches ?? false)
  function onChange(event: MediaQueryListEvent) {
    if (getAppearance() === 'system') applyAppearance('system', event.matches)
  }
  media?.addEventListener('change', onChange)
  return () => media?.removeEventListener('change', onChange)
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => { listeners.delete(listener) }
}

export function setAppearance(preference: Appearance) {
  applyAppearance(preference, window.matchMedia?.(systemQuery).matches ?? false)
  try {
    window.localStorage.setItem(storageKey, preference)
  } catch {
    // The setting is still usable on this page when storage is unavailable.
  }
  for (const listener of listeners) listener()
}

export function useAppearance() {
  return useSyncExternalStore(subscribe, getAppearance)
}
