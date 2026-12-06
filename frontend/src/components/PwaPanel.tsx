import { useEffect, useState, useSyncExternalStore } from 'react'
import { subscribeInstall, getInstallPrompt, clearInstallPrompt } from '../pwa'

export default function PwaPanel() {
  const install = useSyncExternalStore(subscribeInstall, getInstallPrompt)
  const [installed, setInstalled] = useState(() => window.matchMedia('(display-mode: standalone)').matches)
  const [registration, setRegistration] = useState<ServiceWorkerRegistration | null>(null)
  const [update, setUpdate] = useState(false)
  const [message, setMessage] = useState('')
  useEffect(() => {
    const didInstall = () => { setInstalled(true) }
    window.addEventListener('appinstalled', didInstall)
    let active = true
    let observed: ServiceWorkerRegistration | null = null
    let worker: ServiceWorker | null = null
    const check = () => { if (active && observed?.waiting) setUpdate(true) }
    const found = () => {
      worker = observed?.installing ?? null
      worker?.addEventListener('statechange', check)
    }
    if (import.meta.env.PROD && 'serviceWorker' in navigator) navigator.serviceWorker.ready.then(value => {
      if (!active || !value) return
      observed = value; setRegistration(value); check(); found()
      value.addEventListener('updatefound', found)
    }).catch(() => { if (active) setMessage('앱 업데이트 상태를 확인하지 못했습니다. 다시 접속해주세요.') })
    return () => {
      active = false
      window.removeEventListener('appinstalled', didInstall)
      observed?.removeEventListener('updatefound', found); worker?.removeEventListener('statechange', check)
    }
  }, [])
  async function installApp() {
    if (!install) return
    try { await install.prompt(); const result = await install.userChoice; setMessage(result.outcome === 'accepted' ? '설치를 요청했습니다.' : '설치는 나중에 다시 진행할 수 있습니다.') }
    catch { setMessage('브라우저 메뉴에서 앱 설치 또는 홈 화면에 추가를 선택해주세요.') }
    finally { clearInstallPrompt() }
  }
  function applyUpdate() {
    if (!registration?.waiting) return
    // Reload only after the user explicitly chose to update; preserve other tabs' forms.
    const waiting = registration.waiting
    const activated = () => {
      if (waiting.state === 'activated') { waiting.removeEventListener('statechange', activated); window.location.reload() }
    }
    waiting.addEventListener('statechange', activated)
    waiting.postMessage({ type: 'SKIP_WAITING' })
    // No clients.claim(): the waiting worker becomes controller on next navigation.
    setMessage('업데이트를 적용합니다. 잠시 후 다시 접속해주세요.')
  }
  return <section className="mb-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
    <h2 className="text-xl font-bold">앱 설치와 업데이트</h2>
    <p className="mt-3 text-sm leading-7 text-slate-600">{installed ? '앱 모드로 이용하고 있습니다.' : install ? '홈 화면에 코드잇다를 추가해 빠르게 접속하세요.' : '지원하는 브라우저 메뉴에서 앱 설치 또는 홈 화면에 추가를 선택할 수 있습니다.'}</p>
    {!import.meta.env.PROD && <p className="mt-3 text-sm text-slate-500">앱 설치·업데이트는 배포용 빌드에서 확인할 수 있습니다.</p>}
    {install && !installed && <button type="button" onClick={installApp} className="mt-4 rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white">앱 설치</button>}
    {update && <div className="mt-4"><p className="text-sm text-emerald-800">새 버전이 준비됐습니다. 저장하지 않은 입력을 확인한 뒤 업데이트해주세요.</p><button type="button" onClick={applyUpdate} className="mt-3 rounded-xl border border-emerald-700 px-5 py-3 text-sm font-bold text-emerald-800">새 버전으로 다시 열기</button></div>}
    {message && <p role="status" className="mt-4 text-sm text-emerald-800">{message}</p>}
  </section>
}
