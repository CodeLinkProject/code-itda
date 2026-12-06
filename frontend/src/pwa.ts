type InstallEvent = Event & { prompt: () => Promise<void>; userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }> }
let pending: InstallEvent | null = null
const listeners = new Set<() => void>()
export const subscribeInstall = (listener: () => void) => { listeners.add(listener); return () => { listeners.delete(listener) } }
export const getInstallPrompt = () => pending
// Capture before a user opens Settings; browsers may emit this event only once per visit.
window.addEventListener('beforeinstallprompt', event => {
  if (!import.meta.env.PROD) return
  event.preventDefault(); pending = event as InstallEvent
  listeners.forEach(listener => listener())
})
window.addEventListener('appinstalled', () => { pending = null; listeners.forEach(listener => listener()) })
export function clearInstallPrompt() { pending = null; listeners.forEach(listener => listener()) }
