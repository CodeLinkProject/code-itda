import { useEffect, useState } from 'react'
import { githubAvailability, startGitHubLogin } from '../api/github-oauth'

export default function GitHubSignInButton() {
  const [enabled, setEnabled] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => {
    const controller = new AbortController()
    githubAvailability(controller.signal).then(data => { if (!controller.signal.aborted) setEnabled(data.enabled) })
      .catch(() => { if (!controller.signal.aborted) setEnabled(false) })
    return () => controller.abort()
  }, [])
  async function start() {
    if (busy) return
    setBusy(true); setError('')
    try { window.location.assign((await startGitHubLogin()).authorizationUrl) }
    catch (cause) { setError(cause instanceof Error ? cause.message : 'GitHub 로그인을 시작하지 못했습니다.'); setBusy(false) }
  }
  return <div className="mt-5"><button type="button" className="secondary-button" disabled={!enabled || busy} onClick={() => void start()}>{busy ? 'GitHub로 이동 중…' : enabled ? 'GitHub로 계속하기' : 'GitHub 로그인 준비 중'}</button>{error && <p role="alert" className="mt-3 text-sm text-red-700">{error}</p>}</div>
}
