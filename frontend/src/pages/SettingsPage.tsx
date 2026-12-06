import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError, changePassword } from '../api/auth'
import type { Member } from '../api/auth'
import { updateNickname } from '../api/member'
import GitHubConnectionPanel from '../components/GitHubConnectionPanel'
import { EmailVerificationPanel } from './AccountMailPages'
import LearningSettingsPanel from '../components/LearningSettingsPanel'
import PwaPanel from '../components/PwaPanel'

type Props = {
  token: string; member: Member
  onMemberChange: (member: Member) => void
  onSignedOut: (message: string) => void
}

export default function SettingsPage({ token, member, onMemberChange, onSignedOut }: Props) {
  const navigate = useNavigate()
  const [nickname, setNickname] = useState(member.nickname)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [visible, setVisible] = useState(false)
  const [busy, setBusy] = useState<'profile' | 'password' | null>(null)
  const [profileMessage, setProfileMessage] = useState('')
  const [profileError, setProfileError] = useState('')
  const [passwordError, setPasswordError] = useState('')

  function handleExpired(cause: unknown) {
    if (cause instanceof ApiError && cause.status === 401) {
      onSignedOut('로그인이 만료되었습니다. 다시 로그인해주세요.')
      navigate('/login', { replace: true })
      return true
    }
    return false
  }
  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    setProfileMessage(''); setProfileError('')
    if (!nickname.trim()) { setProfileError('닉네임을 입력해주세요.'); return }
    setBusy('profile')
    try {
      const updated = await updateNickname(token, nickname.trim())
      onMemberChange(updated)
      setNickname(updated.nickname)
      setProfileMessage('닉네임을 저장했습니다.')
    } catch (cause) {
      if (!handleExpired(cause)) setProfileError(cause instanceof Error ? cause.message : '닉네임을 저장하지 못했습니다.')
    } finally { setBusy(null) }
  }
  async function savePassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    setPasswordError('')
    if (newPassword !== confirmation) { setPasswordError('새 비밀번호가 일치하지 않습니다.'); return }
    if (currentPassword === newPassword) { setPasswordError('현재 비밀번호와 다른 새 비밀번호를 입력해주세요.'); return }
    setBusy('password')
    try {
      await changePassword(token, currentPassword, newPassword)
      onSignedOut('비밀번호가 변경되어 모든 기기에서 로그아웃되었습니다. 새 비밀번호로 로그인해주세요.')
      navigate('/login', { replace: true })
    } catch (cause) {
      if (!handleExpired(cause)) setPasswordError(cause instanceof Error ? cause.message : '비밀번호를 변경하지 못했습니다.')
    } finally {
      setCurrentPassword(''); setNewPassword(''); setConfirmation(''); setBusy(null)
    }
  }

  const inputClass = 'mt-2 w-full rounded-xl border border-slate-300 bg-white px-4 py-3'
  const buttonClass = 'rounded-xl bg-emerald-700 px-5 py-3 text-sm font-bold text-white disabled:cursor-wait disabled:opacity-50'
  return <main className="mx-auto min-h-dvh max-w-4xl px-5 py-7 pb-16 sm:px-8">
    <nav className="mb-8 flex flex-wrap justify-between gap-4 border-b border-slate-200 pb-5" aria-label="학습 메뉴"><Link to="/" className="text-xl font-extrabold text-emerald-800">코드잇다.</Link><div className="flex flex-wrap gap-4 text-sm font-semibold"><Link to="/concepts">개념맵</Link><Link to="/statistics">통계</Link><Link to="/settings" aria-current="page" className="text-emerald-700">설정</Link><Link to="/">내 계정</Link></div></nav>
    <header className="mb-8"><p className="text-xs font-bold tracking-widest text-emerald-700">MY ACCOUNT</p><h1 className="mt-3 text-3xl font-extrabold">계정 설정</h1><p className="mt-3 leading-7 text-slate-600">내 정보를 확인하고 닉네임과 비밀번호를 관리하세요.</p></header>
    <section aria-labelledby="account-title" className="mb-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
      <h2 id="account-title" className="text-xl font-bold">계정 정보</h2><dl className="mt-5 space-y-4 text-sm"><div><dt className="text-slate-500">이메일</dt><dd className="mt-1 break-all font-semibold">{member.email}</dd></div><div><dt className="text-slate-500">가입일</dt><dd className="mt-1 font-semibold">{new Date(member.createdAt).toLocaleDateString('ko-KR')}</dd></div></dl>
    </section>
    <section aria-labelledby="nickname-title" className="mb-6 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
      <h2 id="nickname-title" className="text-xl font-bold">닉네임 수정</h2>
      <form onSubmit={saveProfile} aria-busy={busy === 'profile'} className="mt-5"><fieldset disabled={busy !== null} className="space-y-4">
        <label className="block text-sm font-semibold">닉네임<input className={inputClass} name="nickname" autoComplete="nickname" required maxLength={30} value={nickname} onChange={e => { setNickname(e.target.value); setProfileMessage(''); setProfileError('') }} aria-describedby="nickname-hint" /></label><p id="nickname-hint" className="text-sm text-slate-500">1~30자, 앞뒤 공백은 제거됩니다. 다른 사람과 같은 닉네임을 사용할 수 있어요.</p>
        {profileMessage && <p role="status" className="text-sm text-emerald-800">{profileMessage}</p>}{profileError && <p role="alert" className="text-sm text-red-700">{profileError}</p>}
        <button className={buttonClass} type="submit" disabled={busy !== null || nickname.trim() === member.nickname}>{busy === 'profile' ? '저장 중…' : '닉네임 저장'}</button>
      </fieldset></form>
    </section>
    <section aria-labelledby="password-title" className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
      <h2 id="password-title" className="text-xl font-bold">비밀번호 변경</h2><p className="mt-3 text-sm leading-6 text-slate-600">변경하면 현재 기기를 포함한 모든 기기에서 로그아웃됩니다. 새 비밀번호로 다시 로그인해주세요.</p>
      <form onSubmit={savePassword} aria-busy={busy === 'password'} className="mt-5"><fieldset disabled={busy !== null} className="space-y-4">
        <input type="text" name="username" autoComplete="username" value={member.email} readOnly hidden />
        <label className="block text-sm font-semibold">현재 비밀번호<input className={inputClass} name="currentPassword" type={visible ? 'text' : 'password'} autoComplete="current-password" required maxLength={64} value={currentPassword} onChange={e => setCurrentPassword(e.target.value)} /></label>
        <label className="block text-sm font-semibold">새 비밀번호<input className={inputClass} name="newPassword" type={visible ? 'text' : 'password'} autoComplete="new-password" required minLength={10} maxLength={64} pattern="[ -~]+" title="영문·숫자·기호 10~64자를 사용해주세요." aria-describedby="new-password-hint" value={newPassword} onChange={e => setNewPassword(e.target.value)} /></label>
        <p id="new-password-hint" className="text-sm text-slate-500">영문·숫자·기호로 10~64자를 입력해주세요.</p>
        <label className="block text-sm font-semibold">새 비밀번호 확인<input className={inputClass} name="confirmation" type={visible ? 'text' : 'password'} autoComplete="new-password" required minLength={10} maxLength={64} value={confirmation} onChange={e => setConfirmation(e.target.value)} /></label>
        <button type="button" className="text-sm font-semibold text-emerald-800 underline" onClick={() => setVisible(value => !value)} aria-pressed={visible}>{visible ? '비밀번호 숨기기' : '비밀번호 표시'}</button>
        {passwordError && <p role="alert" className="text-sm text-red-700">{passwordError}</p>}
        <div><button className={buttonClass} type="submit">{busy === 'password' ? '변경 중…' : '비밀번호 변경 후 다시 로그인'}</button></div>
      </fieldset></form>
    </section>
    <LearningSettingsPanel token={token} />
    <EmailVerificationPanel token={token} onSignedOut={onSignedOut} />
    <GitHubConnectionPanel token={token} onSignedOut={onSignedOut} />
    <PwaPanel />
  </main>
}
