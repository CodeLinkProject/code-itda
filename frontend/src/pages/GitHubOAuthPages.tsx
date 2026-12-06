import { useEffect, useState } from 'react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router'
import { getMe } from '../api/auth'
import type { LoginResult, Member } from '../api/auth'
import { finishGitHubRegistration, pendingGitHubRegistration } from '../api/github-oauth'
import type { GitHubRegistration } from '../api/github-oauth'

export function GitHubOAuthResultPage({ signedIn }: { signedIn: boolean }) {
  const [params] = useSearchParams()
  const status = params.get('status'), code = params.get('error')
  const messages: Record<string, string> = {
    GITHUB_AUTHORIZATION_DENIED: 'GitHub 인증을 취소했습니다. 원할 때 다시 시작할 수 있어요.',
    GITHUB_OAUTH_STATE_INVALID: '인증 요청이 만료되었거나 시작한 브라우저와 다릅니다. 같은 브라우저에서 다시 시작해주세요.',
    GITHUB_EXISTING_EMAIL_REQUIRES_LINK: '같은 이메일로 가입한 서비스 계정이 있습니다. 이메일·비밀번호로 로그인한 뒤 설정에서 GitHub를 연결해주세요.',
    GITHUB_ALREADY_LINKED: '이미 다른 계정에 연결돼 있습니다. 기존 연결을 확인해주세요.',
    GITHUB_VERIFIED_EMAIL_REQUIRED: 'GitHub에서 확인된 이메일이 필요합니다. 기존 서비스 계정으로 로그인한 뒤 연결할 수도 있습니다.',
    GITHUB_LINK_SESSION_EXPIRED: '로그인 상태가 변경되었습니다. 다시 로그인한 뒤 GitHub 연결을 시작해주세요.',
    GITHUB_OAUTH_NOT_CONFIGURED: 'GitHub 로그인을 아직 준비 중입니다. 이메일 로그인을 이용해주세요.',
  }
  if (!code && signedIn && (status === 'login' || status === 'linked')) return <Navigate to={status === 'linked' ? '/settings' : '/'} replace />
  return <main className="mx-auto max-w-xl px-5 py-16"><Link to="/" className="text-xl font-bold text-emerald-800">코드잇다.</Link><h1 className="mt-8 text-2xl font-bold">GitHub 인증 확인</h1><p role="status" className="mt-4 leading-8 text-slate-600">{code ? messages[code] ?? 'GitHub 인증을 완료하지 못했습니다. 잠시 후 다시 시작해주세요.' : '로그인 상태를 확인하지 못했습니다. 페이지를 새로고침하거나 다시 로그인해주세요.'}</p><div className="mt-8 flex gap-5 font-semibold text-emerald-800"><Link to="/login" className="underline">로그인</Link>{signedIn && <Link to="/settings" className="underline">계정 설정</Link>}</div></main>
}

export function GitHubRegistrationPage({ onSession }: { onSession: (result: LoginResult, member: Member) => void }) {
  const navigate = useNavigate()
  const [pending, setPending] = useState<GitHubRegistration | null>(null)
  const [nickname, setNickname] = useState('')
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  useEffect(() => {
    const controller = new AbortController()
    pendingGitHubRegistration(controller.signal).then(data => {
      if (!controller.signal.aborted) { setPending(data); setNickname(data.githubLogin.slice(0, 30)) }
    }).catch(cause => { if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : '가입 요청을 확인하지 못했습니다.') })
    return () => controller.abort()
  }, [])
  async function register() {
    if (busy || !pending) return
    setError('')
    if (!nickname.trim()) { setError('닉네임을 입력해주세요.'); return }
    if (password !== confirmation) { setError('비밀번호가 일치하지 않습니다.'); return }
    setBusy(true)
    let created = false
    try {
      const result = await finishGitHubRegistration(password, nickname.trim())
      created = true
      const member = await getMe(result.accessToken)
      onSession(result, member)
      navigate('/', { replace: true })
    } catch (cause) { setError(created ? '가입은 완료됐습니다. 로그인 화면에서 서비스 비밀번호로 로그인해주세요.' : cause instanceof Error ? cause.message : '가입을 완료하지 못했습니다.') }
    finally { setBusy(false); setPassword(''); setConfirmation('') }
  }
  return <main className="mx-auto min-h-dvh max-w-xl px-5 py-12"><Link to="/" className="text-xl font-bold text-emerald-800">코드잇다.</Link><h1 className="mt-8 text-3xl font-extrabold">GitHub로 첫 연결</h1><p className="mt-4 leading-7 text-slate-600">확인된 이메일로 새 계정을 만듭니다. GitHub 연결을 해제해도 사용할 수 있도록 서비스 비밀번호를 설정해주세요.</p>
    {!pending && !error && <p role="status" className="mt-6">GitHub 확인 정보를 불러오고 있어요…</p>}
    {pending && <form className="mt-8 rounded-2xl border border-slate-200 bg-white p-6" onSubmit={e => { e.preventDefault(); void register() }}><fieldset disabled={busy} className="space-y-5">
      <div><span className="text-sm text-slate-500">GitHub에서 확인한 이메일</span><p className="mt-1 break-all font-semibold">{pending.email}</p></div>
      <input type="text" autoComplete="username" value={pending.email} hidden readOnly />
      <label className="block text-sm font-semibold">닉네임<input className="mt-2 w-full rounded-xl border border-slate-300 p-3" autoComplete="nickname" required maxLength={30} value={nickname} onChange={e => setNickname(e.target.value)} /></label>
      <label className="block text-sm font-semibold">서비스 비밀번호<input type="password" className="mt-2 w-full rounded-xl border border-slate-300 p-3" autoComplete="new-password" required minLength={10} maxLength={64} pattern="[ -~]+" value={password} onChange={e => setPassword(e.target.value)} aria-describedby="oauth-password-hint" /></label>
      <p id="oauth-password-hint" className="text-sm text-slate-500">영문·숫자·기호 10~64자. GitHub 비밀번호와는 별개입니다.</p>
      <label className="block text-sm font-semibold">비밀번호 확인<input type="password" className="mt-2 w-full rounded-xl border border-slate-300 p-3" autoComplete="new-password" required minLength={10} maxLength={64} value={confirmation} onChange={e => setConfirmation(e.target.value)} /></label>
      <button type="submit" className="w-full rounded-xl bg-emerald-700 px-5 py-3 font-bold text-white">{busy ? '가입 중…' : '계정 만들고 시작하기'}</button>
    </fieldset></form>}
    {error && <p role="alert" className="mt-6 text-sm leading-7 text-red-700">{error}</p>}
    <Link className="mt-6 inline-block font-semibold text-emerald-800 underline" to="/login">로그인 화면으로</Link>
  </main>
}
