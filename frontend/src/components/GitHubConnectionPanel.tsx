import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { Link } from 'react-router'
import { ApiError } from '../api/auth'
import { githubConnection, startGitHubLink, unlinkGitHub } from '../api/github-oauth'
import type { GitHubConnection } from '../api/github-oauth'

export default function GitHubConnectionPanel({ token, onSignedOut }: { token: string; onSignedOut: (message: string) => void }) {
  const navigate = useNavigate()
  const [connection, setConnection] = useState<GitHubConnection | null>(null)
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    githubConnection(token, controller.signal).then(data => { if (!controller.signal.aborted) { setConnection(data); setError('') } })
      .catch(cause => { if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : '연결 상태를 불러오지 못했습니다.') })
    return () => controller.abort()
  }, [token, attempt])
  function showError(cause: unknown) {
    if (cause instanceof ApiError && cause.status === 401) {
      onSignedOut('로그인이 만료되었습니다. 다시 로그인해주세요.')
      navigate('/login', { replace: true })
    } else setError(cause instanceof Error ? cause.message : 'GitHub 연결을 처리하지 못했습니다.')
  }
  async function connect() {
    if (busy) return
    setBusy(true); setError('')
    try { window.location.assign((await startGitHubLink(token)).authorizationUrl) }
    catch (cause) { showError(cause); setBusy(false) }
  }
  async function disconnect() {
    if (busy) return
    setBusy(true); setError('')
    try {
      await unlinkGitHub(token, password)
      onSignedOut('GitHub 연결을 해제했습니다. 모든 기기에서 로그아웃되어 서비스 비밀번호로 다시 로그인해야 합니다.')
      navigate('/login', { replace: true })
    } catch (cause) { showError(cause) }
    finally { setBusy(false); setPassword('') }
  }
  return <section aria-labelledby="github-title" className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
    <h2 id="github-title" className="text-xl font-bold">GitHub 계정 연결</h2>
    {connection === null && !error && <p role="status" className="mt-4 text-sm text-slate-500">연결 상태를 확인하고 있어요…</p>}
    {error && <div className="mt-4 text-sm text-red-700" role="alert"><p>{error}</p>{!connection && <button type="button" className="mt-2 underline" onClick={() => setAttempt(v => v + 1)}>다시 확인</button>}</div>}
    {connection && (connection.connected ? <>
      <p className="mt-4 text-sm leading-7"><a href={connection.profileUrl ?? undefined} target="_blank" rel="noreferrer" className="font-bold text-emerald-800 underline">{connection.login}</a> 계정이 연결돼 있어요.</p>
      <p className="mt-2 text-sm text-slate-500">{connection.linkedAt && new Date(connection.linkedAt).toLocaleDateString('ko-KR')} 연결 · 다음부터 GitHub로 로그인할 수 있습니다.</p>
      <Link to="/mycode" className="mt-4 inline-flex items-center justify-center rounded-xl bg-emerald-700 px-5 py-3 text-center text-sm font-bold text-white hover:bg-emerald-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700">공개 저장소 선택하고 MyCode 분석하기</Link>
      <form className="mt-5 space-y-4 border-t border-slate-100 pt-5" onSubmit={e => { e.preventDefault(); void disconnect() }}>
        <p className="text-sm leading-6 text-slate-600">연결을 해제하면 모든 기기에서 로그아웃됩니다. 이후에는 서비스 이메일과 비밀번호로 로그인할 수 있어요.</p>
        <label className="block text-sm font-semibold">서비스 비밀번호 확인<input type="password" autoComplete="current-password" required maxLength={64} disabled={busy} className="mt-2 w-full rounded-xl border border-slate-300 p-3" value={password} onChange={e => setPassword(e.target.value)} /></label>
        <button type="submit" disabled={busy} className="rounded-xl border border-red-300 px-5 py-3 text-sm font-bold text-red-700 disabled:opacity-50">{busy ? '처리 중…' : 'GitHub 연결 해제'}</button>
      </form>
    </> : <><p className="mt-3 text-sm leading-7 text-slate-600">GitHub에서 본인 계정을 확인한 뒤 현재 서비스 계정에 연결합니다. 이메일이 같아도 다른 서비스 계정과 자동으로 합치지 않습니다.</p><button type="button" disabled={busy || !connection.enabled} onClick={() => void connect()} className="mt-4 rounded-xl bg-slate-900 px-5 py-3 text-sm font-bold text-white disabled:opacity-50">{busy ? 'GitHub로 이동 중…' : connection.enabled ? 'GitHub 계정 연결하기' : 'GitHub 연결 준비 중'}</button></>)}
  </section>
}
