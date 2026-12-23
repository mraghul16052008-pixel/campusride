import { Link, useNavigate, type LinkProps } from 'react-router-dom'

import type { AccessDirection } from './accessRoles'
const inFlight = new WeakSet<HTMLElement>()

/** Animate the live panel, never a snapshot of a form or password. */
export function AccessMotionLink({ direction = 'forward', onClick, ...props }: LinkProps & { direction?: AccessDirection }) {
  const navigate = useNavigate()
  const state = { accessMotion: direction }
  return <Link {...props} state={state} onClick={event => {
    onClick?.(event)
    if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey ||
      (props.target && props.target !== '_self') || props.reloadDocument || props.download) return
    const panel = document.querySelector<HTMLElement>('.cr-auth-card')
    if (!panel || typeof panel.animate !== 'function' || document.documentElement.hasAttribute('data-reduce-motion') ||
       window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return
    event.preventDefault()
    if (inFlight.has(panel)) return
    inFlight.add(panel)
    const x = direction === 'back' ? 24 : -24
    const animation = panel.animate([
      { transform: 'translateX(0)', opacity: 1 },
      { transform: 'translateX(' + x + 'px)', opacity: 0 },
    ], { duration: 165, easing: 'cubic-bezier(.4,0,.65,1)', fill: 'both' })
    void animation.finished.then(async () => {
      if (panel.isConnected) await navigate(props.to, { state, replace: props.replace, relative: props.relative })
    }).catch(() => { /* A cancelled animation must not replay navigation. */ }).finally(() => {
      animation.cancel()
      inFlight.delete(panel)
    })
  }} />
}
