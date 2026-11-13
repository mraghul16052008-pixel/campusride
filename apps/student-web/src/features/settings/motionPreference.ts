const key = 'campusride.motion.v1'
export function readReducedMotion(): boolean {
 try { const value: unknown = JSON.parse(localStorage.getItem(key) ?? 'null'); return typeof value === 'object' && value !== null && 'version' in value && value.version === 1 && 'reduce' in value && value.reduce === true } catch { return false }
}
export function applyReducedMotion(reduce: boolean) {
 document.documentElement.toggleAttribute('data-reduce-motion', reduce)
}
export function saveReducedMotion(reduce: boolean): boolean {
 applyReducedMotion(reduce)
 try { localStorage.setItem(key, JSON.stringify({ version: 1, reduce })); return true } catch { return false }
}
