import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router'
import { request, withSessionLock } from '../api/auth'

// Keep tokens in memory and remove the URL fragment before any API request or navigation.
// Module capture also survives React StrictMode's repeated initializer calls.
let actionToken = ''
function captureMailToken() {
  if (!['/verify-email', '/reset-password'].includes(window.location.pathname)) return
  const value = new URLSearchParams(window.location.hash.slice(1)).get('token')
  if (value) actionToken = /^[A-Za-z0-9_-]{43}$/.test(value) ? value : ''
  if (window.location.hash) window.history.replaceState(null, '', window.location.pathname + window.location.search)
}
captureMailToken()

const input = 'mt-2 w-full rounded-xl border border-slate-300 p-3'
const button = 'mt-5 rounded-xl bg-emerald-700 px-5 py-3 font-bold text-white disabled:opacity-50'

export function AccountMailPage({ mode, onReset }: { mode: 'forgot' | 'reset' | 'verify'; onReset?: () => void }) {
  const [token] = useState(() => { captureMailToken(); return actionToken })
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [mail, setMail] = useState<{ enabled: boolean; mode: string } | null>(null)
  useEffect(() => {
    if (mode !== 'forgot') return
    let active = true
    request<{ enabled: boolean; mode: string }>('/auth/mail/status').then(value => { if (active) setMail(value) })
      .catch(cause => { if (active) setError(cause instanceof Error ? cause.message : '설정을 확인하지 못했습니다.') })
    return () => { active = false }
  }, [mode])
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || done) return
    setError('')
    if (mode === 'reset' && password !== confirmation) { setError('비밀번호가 일치하지 않습니다.'); return }
    setBusy(true)
    try {
      if (mode === 'forgot') {
        const result = await request<{ message: string }>('/auth/password-reset/request', { method: 'POST', body: JSON.stringify({ email: email.trim() }) })
        setMessage(result.message)
      } else if (mode === 'verify') {
        await request<void>('/auth/email-verification/confirm', { method: 'POST', body: JSON.stringify({ token }) })
        setMessage('이메일 인증을 완료했습니다. 설정 화면에서 상태를 확인할 수 있습니다.')
      } else {
        await withSessionLock(() => request<void>('/auth/password-reset/confirm', { method: 'POST', body: JSON.stringify({ token, newPassword: password }) }))
        onReset?.()
        setMessage('비밀번호를 재설정했습니다. 모든 기기에서 로그아웃되었습니다. 새 비밀번호로 로그인해주세요.')
      }
      if (mode !== 'forgot') { actionToken = ''; setPassword(''); setConfirmation('') }
      setDone(true)
    } catch (cause) { setError(cause instanceof Error ? cause.message : '요청을 처리하지 못했습니다.') }
    finally { setBusy(false) }
  }
  const title = mode === 'forgot' ? '비밀번호 찾기' : mode === 'reset' ? '비밀번호 재설정' : '이메일 인증'
  return <main className="mx-auto min-h-dvh max-w-lg px-5 py-12">
    <Link to="/" className="font-bold text-emerald-800">코드잇다.</Link><h1 className="mt-8 text-3xl font-bold">{title}</h1>
    <p className="my-5 text-sm leading-6 text-slate-600">{mode === 'forgot' ? '가입한 이메일로 15분 동안 유효한 재설정 링크를 요청하세요.' : mode === 'verify' ? '아래 버튼을 누르면 이메일 인증이 완료됩니다. 링크는 30분 동안 한 번 사용할 수 있습니다.' : '영문·숫자·기호로 10~64자의 새 비밀번호를 입력해주세요.'}</p>
    {mode === 'forgot' && mail?.mode === 'local' && <p className="mb-4 text-sm text-amber-800">로컬 개발 모드입니다. 서버 실행 창에 표시된 로컬 메일함에서 링크를 확인하세요.</p>}
    {mode === 'forgot' && mail && !mail.enabled && <p role="status">메일 발송 설정을 준비 중입니다.</p>}
    {mode !== 'forgot' && !token && <p role="alert">인증 링크를 다시 열거나 새 링크를 요청해주세요.</p>}
    {!done && <form onSubmit={submit}><fieldset disabled={busy || (mode === 'forgot' ? !mail?.enabled : !token)}>
      {mode === 'forgot' && <label className="block font-semibold">가입 이메일<input className={input} type="email" autoComplete="email" required maxLength={254} value={email} onChange={e => setEmail(e.target.value)} /></label>}
      {mode === 'reset' && <><label className="block font-semibold">새 비밀번호<input className={input} type="password" autoComplete="new-password" required minLength={10} maxLength={64} pattern="[ -~]+" value={password} onChange={e => setPassword(e.target.value)} /></label><label className="mt-4 block font-semibold">비밀번호 확인<input className={input} type="password" autoComplete="new-password" required minLength={10} maxLength={64} value={confirmation} onChange={e => setConfirmation(e.target.value)} /></label></>}
      <button className={button} type="submit">{busy ? '처리 중…' : mode === 'forgot' ? '재설정 링크 요청' : mode === 'verify' ? '이메일 인증 완료하기' : '비밀번호 재설정'}</button>
    </fieldset></form>}
    {error && <p className="mt-4 text-red-700" role="alert">{error}</p>}{message && <p className="mt-4 text-emerald-800" role="status">{message}</p>}
    <div className="mt-8 flex gap-5 text-sm font-semibold text-emerald-800"><Link to="/login">로그인</Link><Link to="/settings">계정 설정</Link>{mode === 'reset' && <Link to="/forgot-password">새 링크 요청</Link>}</div>
  </main>
}

export function EmailVerificationPanel({ token, onSignedOut }: { token: string; onSignedOut: (message: string) => void }) {
  const [status, setStatus] = useState<{ verified: boolean; deliveryEnabled: boolean; deliveryMode: string } | null>(null)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [reload, setReload] = useState(0)
  useEffect(() => {
    let active = true
    request<{ verified: boolean; deliveryEnabled: boolean; deliveryMode: string }>('/members/me/email-verification', { headers: { Authorization: 'Bearer ' + token } })
      .then(value => { if (active) { setStatus(value); setError('') } })
      .catch(cause => { if (active) setError(cause instanceof Error ? cause.message : '상태를 확인하지 못했습니다.') })
    return () => { active = false }
  }, [token, reload])
  async function send() {
    setBusy(true); setError(''); setMessage('')
    try {
      await request<void>('/members/me/email-verification/request', { method: 'POST', headers: { Authorization: 'Bearer ' + token } })
      setMessage('인증 링크를 요청했습니다. 30분 안에 메일함에서 링크를 열어주세요. 재요청은 1분 후 가능합니다.')
    } catch (cause) {
      if (cause instanceof Error && 'status' in cause && cause.status === 401) onSignedOut('다시 로그인해주세요.')
      else setError(cause instanceof Error ? cause.message : '요청을 처리하지 못했습니다.')
    } finally { setBusy(false) }
  }
  return <section className="mb-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
    <h2 className="text-xl font-bold">이메일 인증</h2><p className="mt-3 text-sm">{status ? status.verified ? '인증 완료' : '아직 이메일 인증을 완료하지 않았습니다.' : '상태 확인 중…'}</p>
    {status && !status.verified && <><p className="mt-3 text-sm text-slate-600">{status.deliveryMode === 'local' ? '서버 실행 창에 표시된 로컬 메일함에서 확인하세요. 실제 이메일은 발송되지 않습니다.' : status.deliveryEnabled ? '가입한 이메일로 인증 링크를 보냅니다.' : '메일 발송 설정을 준비 중입니다.'}</p><button type="button" className={button} disabled={busy || !status.deliveryEnabled} onClick={send}>{busy ? '요청 중…' : '인증 링크 요청'}</button></>}
    <button type="button" className="ml-4 mt-4 text-sm font-semibold text-emerald-800 underline" onClick={() => setReload(v => v + 1)}>상태 새로고침</button>
    {message && <p className="mt-4 text-sm text-emerald-800" role="status">{message}</p>}{error && <p className="mt-4 text-sm text-red-700" role="alert">{error}</p>}
  </section>
}
