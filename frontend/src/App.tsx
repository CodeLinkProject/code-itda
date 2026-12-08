import { AuthTokenContext } from './api/session-context'
import { LearningLayout } from './features/learning/LearningLayout'
import { LearningHomePage } from './features/learning/LearningHomePage'
import { LearningReviewsPage } from './features/learning/LearningReviewsPage'
import { QuizPage } from './features/learning/QuizPage'
import { QuizExplanationPage } from './features/learning/QuizExplanationPage'
import { QuizResultPage } from './features/learning/QuizResultPage'
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes, useNavigate } from 'react-router'
import HealthPage from './pages/HealthPage'
import StatisticsPage from './pages/StatisticsPage'
import SettingsPage from './pages/SettingsPage'
import { AccountMailPage } from './pages/AccountMailPages'
import MyCodePage from './pages/MyCodePage'
import GitHubSignInButton from './components/GitHubSignInButton'
import { GitHubOAuthResultPage, GitHubRegistrationPage } from './pages/GitHubOAuthPages'
import { ConceptsPage, ConceptDetailPage } from './pages/ConceptsPage'
import { ApiError, getMe, login, signup, refreshSession, logoutSession } from './api/auth'
import type { Member } from './api/auth'

type Session = { token: string; member: Member; expiresAt: number }

function Brand() {
  return <Link to="/" className="brand" aria-label="코드잇다 홈"><span className="brand-mark" aria-hidden="true">{'{ }'}</span><span>코드잇다<span className="brand-dot">.</span></span></Link>
}

function Intro() {
  return <aside className="intro">
    <div className="intro-top"><span className="eyebrow">LEARN · CONNECT · GROW</span><span className="intro-tag">나의 CS 학습 공간</span></div>
    <h1>배운 개념이<br />내 코드와 만나는 순간<span className="mint">.</span></h1>
    <p className="intro-copy">흩어져 있던 CS 지식을 하나씩 연결해보세요.<br />이해에서 시작해, 내 것으로 만드는 공부.</p>
    <div className="concept-visual" aria-hidden="true">
      <div className="visual-top"><span className="mini-mark">DB</span><span>지식의 연결</span><span className="visual-label">DATABASE</span></div>
      <div className="map-row"><span className="map-node node-light">관계형 데이터베이스</span></div>
      <div className="map-line" />
      <div className="map-row split"><span className="map-node">데이터 모델링</span><span className="map-node">SQL 기본 및 활용</span></div>
      <div className="map-line" />
      <div className="map-row"><span className="map-node node-active"><span className="tiny-code">{'</>'}</span> 나의 코드</span></div>
      <div className="visual-bottom">개념을 이해하고, 코드로 연결하세요.</div>
    </div>
    <div className="intro-footer"><span>작은 이해가 쌓여, 단단한 실력으로.</span><span>CodeItda</span></div>
  </aside>
}

function AuthForm({ mode, onSession, notice }: {
  mode: 'login' | 'signup'; onSession: (session: Session) => void; notice: string
}) {
  const isSignup = mode === 'signup'
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [nickname, setNickname] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [visible, setVisible] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [retryUntil, setRetryUntil] = useState(0)
  const [currentTime, setCurrentTime] = useState(Date.now)
  const retrySeconds = Math.max(0, Math.ceil((retryUntil - currentTime) / 1000))
  useEffect(() => {
    if (retryUntil === 0) return
    const timer = window.setInterval(() => {
      const now = Date.now()
      setCurrentTime(now)
      if (now >= retryUntil) setRetryUntil(0)
    }, 1000)
    return () => window.clearInterval(timer)
  }, [retryUntil])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || retrySeconds > 0) return
    setError('')
    setSuccess('')
    if (isSignup && password !== confirmation) {
      setError('비밀번호가 일치하지 않습니다.')
      return
    }
    if (isSignup && !nickname.trim()) {
      setError('닉네임을 입력해주세요.')
      return
    }
    setBusy(true)
    try {
      if (isSignup) {
        await signup(email.trim(), password, nickname.trim())
        setPassword('')
        setConfirmation('')
        setSuccess('가입이 완료되었습니다. 이제 로그인해주세요.')
      } else {
        const result = await login(email.trim(), password)
        const member = await getMe(result.accessToken)
        onSession({ token: result.accessToken, member, expiresAt: Date.now() + result.expiresIn * 1000 })
        navigate('/', { replace: true })
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : '요청을 처리하지 못했습니다.')
      if (cause instanceof ApiError && cause.status === 429) {
        const now = Date.now()
        setCurrentTime(now)
        setRetryUntil(now + (cause.retryAfterSeconds ?? 60) * 1000)
      }
    } finally {
      setBusy(false)
    }
  }

  return <section className="auth-area">
    <div className="auth-top"><span>처음부터 차근차근, 함께.</span><Link to="/health">서버 연결 확인</Link></div>
    <div className="auth-content">
      <span className="section-kicker">{isSignup ? 'START YOUR JOURNEY' : 'WELCOME BACK'}</span>
      <h2>{isSignup ? '첫 연결을 시작해볼까요?' : '다시 만나 반가워요'}</h2>
      <p className="subtitle">{isSignup ? '코드잇다와 함께 나만의 지식을 쌓아보세요.' : '오늘도 하나의 개념을 내 것으로 만들어보세요.'}</p>
      <div className="auth-tabs" aria-label="계정 메뉴"><Link className={!isSignup ? 'active' : ''} to="/login" aria-current={!isSignup ? 'page' : undefined}>로그인</Link><Link className={isSignup ? 'active' : ''} to="/signup" aria-current={isSignup ? 'page' : undefined}>회원가입</Link></div>
      {notice && <p className="notice" role="status">{notice}</p>}
      {success ? <div className="success-panel" role="status"><span className="success-icon" aria-hidden="true">✓</span><h3>가입을 환영합니다!</h3><p>{success}</p><Link className="primary-button" to="/login">로그인하러 가기</Link></div> :
      <form onSubmit={submit} aria-busy={busy}>
        <fieldset disabled={busy || retrySeconds > 0}>
          {isSignup && <label className="field">닉네임<input name="nickname" autoComplete="nickname" placeholder="어떻게 불러드릴까요?" required maxLength={30} value={nickname} onChange={e => setNickname(e.target.value)} /></label>}
          <label className="field">이메일<input name="email" type="email" autoComplete="email" placeholder="you@example.com" required maxLength={254} value={email} onChange={e => setEmail(e.target.value)} /></label>
          <label className="field" htmlFor="password">비밀번호</label>
          <div className="password-field"><input id="password" name="password" type={visible ? 'text' : 'password'} autoComplete={isSignup ? 'new-password' : 'current-password'} placeholder={isSignup ? '영문·숫자·기호 10~64자' : '비밀번호를 입력해주세요'} minLength={isSignup ? 10 : undefined} maxLength={64} pattern={isSignup ? '[ -~]+' : undefined} title="영문·숫자·기호를 사용해주세요." required aria-describedby={isSignup ? 'password-hint' : undefined} value={password} onChange={e => setPassword(e.target.value)} /><button type="button" onClick={() => setVisible(!visible)} aria-label={visible ? '비밀번호 숨기기' : '비밀번호 표시'} aria-pressed={visible}>{visible ? '숨기기' : '보기'}</button></div>
          {isSignup && <><p className="field-hint" id="password-hint">영문·숫자·기호로 10~64자를 입력해주세요.</p><label className="field">비밀번호 확인<input name="passwordConfirmation" type={visible ? 'text' : 'password'} autoComplete="new-password" placeholder="비밀번호를 한 번 더 입력해주세요" required maxLength={64} value={confirmation} onChange={e => setConfirmation(e.target.value)} /></label></>}
          {error && <p className="error-message" role="alert">{error}</p>}
          {retrySeconds > 0 && <p className="field-hint">{Math.floor(retrySeconds / 60)}분 {retrySeconds % 60}초 후 다시 시도할 수 있어요.</p>}
          <button className="primary-button" type="submit">{busy ? '처리하고 있어요…' : retrySeconds > 0 ? '잠시 후 다시 시도해주세요' : isSignup ? '회원가입' : '로그인'}</button>
        </fieldset>
      </form>}
      {!success && <p className="switch-copy">{isSignup ? '이미 계정이 있나요?' : '아직 계정이 없나요?'} <Link to={isSignup ? '/login' : '/signup'}>{isSignup ? '로그인' : '회원가입'}</Link></p>}
      {!success && !isSignup && <p className="switch-copy"><Link to="/forgot-password">비밀번호를 잊으셨나요?</Link></p>}
      {!success && <GitHubSignInButton />}
      <div className="auth-footnote"><span className="small-code" aria-hidden="true">{'</>'}</span><span>GitHub 계정 없이도 시작할 수 있어요.</span></div>
    </div>
    <footer className="page-footer">© {new Date().getFullYear()} CodeItda <span>개념과 코드를 잇다.</span></footer>
  </section>
}

function Account({ session, logout }: { session: Session; logout: () => Promise<void> }) {
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  async function refresh() {
    setBusy(true)
    setMessage('')
    try {
      const member = await getMe(session.token)
      setMessage(member.nickname + '님의 계정 정보를 확인했습니다.')
    } catch (cause) {
      if (cause instanceof ApiError && cause.status === 401) await logout()
      else setMessage(cause instanceof Error ? cause.message : '정보를 불러오지 못했습니다.')
    } finally { setBusy(false) }
  }
  return <main className="account-page">
    <header className="account-header"><Brand /><button className="text-button" disabled={busy} onClick={async () => { setBusy(true); try { await logout() } catch (cause) { setMessage(cause instanceof Error ? cause.message : '로그아웃에 실패했습니다.') } finally { setBusy(false) } }}>로그아웃</button></header>
    <section className="account-welcome"><span className="section-kicker">MY LEARNING SPACE</span><h1>{session.member.nickname}님,<br />오늘도 반가워요<span className="brand-dot">.</span></h1><p>배운 개념을 내 것으로 만드는 여정, 코드잇다와 함께해요.</p></section>
    <section className="profile-card"><div className="profile-heading"><div><span className="section-kicker">ACCOUNT</span><h2>내 계정</h2></div><span className="account-badge">로그인 완료</span></div><dl><div><dt>닉네임</dt><dd>{session.member.nickname}</dd></div><div><dt>이메일</dt><dd>{session.member.email}</dd></div><div><dt>가입일</dt><dd>{new Date(session.member.createdAt).toLocaleDateString('ko-KR')}</dd></div></dl><button className="secondary-button" disabled={busy} onClick={refresh}>{busy ? '확인 중…' : '내 정보 다시 확인'}</button>{message && <p className="notice" role="status">{message}</p>}</section>
    <Link to="/concepts" className="primary-button" style={{ maxWidth: 620 }}>개념맵에서 학습 시작하기</Link><p className="account-note">30개 데이터베이스 개념을 학습하고 완료 기록을 남겨보세요.</p>
    <Link to="/statistics" className="secondary-button" style={{ maxWidth: 620 }}>내 학습 통계 보기</Link>
    <Link to="/settings" className="secondary-button" style={{ maxWidth: 620, marginTop: 12 }}>계정 설정</Link>
  </main>
}

function AppRoutes() {
  const [session, setSession] = useState<Session | null>(null)
  const [notice, setNotice] = useState('')
  const [restoring, setRestoring] = useState(true)
  useEffect(() => {
    let cancelled = false
    refreshSession().then(async result => {
      const member = await getMe(result.accessToken)
      if (!cancelled) setSession({ token: result.accessToken, member, expiresAt: Date.now() + result.expiresIn * 1000 })
    }).catch(cause => {
      if (!cancelled && !(cause instanceof ApiError && cause.status === 401)) {
        setNotice('로그인 상태를 확인하지 못했습니다. 서버 연결을 확인한 뒤 다시 시도해주세요.')
      }
    }).finally(() => { if (!cancelled) setRestoring(false) })
    return () => { cancelled = true }
  }, [])
  useEffect(() => {
    if (!session) return
    let cancelled = false
    const timer = window.setTimeout(() => {
      refreshSession().then(async result => {
        const member = await getMe(result.accessToken)
        if (!cancelled) setSession({ token: result.accessToken, member, expiresAt: Date.now() + result.expiresIn * 1000 })
      }).catch(cause => {
        if (!cancelled) {
          setSession(null)
          setNotice(cause instanceof Error ? cause.message : '다시 로그인해주세요.')
        }
      })
    }, Math.max(0, session.expiresAt - Date.now() - 60_000))
    return () => { cancelled = true; window.clearTimeout(timer) }
  }, [session])
  async function logout() {
    await logoutSession()
    setSession(null)
    setNotice('로그아웃되었습니다.')
  }
  function acceptSession(next: Session) { setNotice(''); setSession(next) }
  function updateMember(member: Member) {
    setSession(current => current?.member.memberId === member.memberId ? { ...current, member } : current)
  }
  function signedOut(message: string) { setSession(null); setNotice(message) }
  if (restoring) return <main className="account-page"><Brand /><p className="notice" role="status">로그인 상태를 확인하고 있어요…</p></main>
  const auth = (mode: 'login' | 'signup') => session ? <Navigate to="/" replace /> : <div className="site-shell"><header className="mobile-brand"><Brand /></header><div className="auth-layout"><div className="left-panel"><Brand /><Intro /></div><AuthForm key={mode} mode={mode} notice={notice} onSession={acceptSession} /></div></div>
  return <Routes>
    <Route path="/account" element={session ? <Account session={session} logout={logout} /> : <Navigate to="/login" replace />} />
    <Route path="/login" element={auth('login')} />
    <Route path="/signup" element={auth('signup')} />
    <Route path="/health" element={<HealthPage />} />
    <Route path="/forgot-password" element={<AccountMailPage key="forgot" mode="forgot" />} />
    <Route path="/reset-password" element={<AccountMailPage key="reset" mode="reset" onReset={() => signedOut('비밀번호가 재설정되었습니다. 새 비밀번호로 로그인해주세요.')} />} />
    <Route path="/verify-email" element={<AccountMailPage key="verify" mode="verify" />} />
    <Route element={session ? <AuthTokenContext.Provider value={session.token}><LearningLayout /></AuthTokenContext.Provider> : <Navigate to="/login" replace />}>
      <Route index element={<LearningHomePage />} />
      <Route path="/quiz" element={<Navigate to="/" replace />} />
      <Route path="/quiz/:sessionId" element={<QuizPage />} />
      <Route path="/quiz/:sessionId/explanations/:position" element={session && <QuizExplanationPage token={session.token} memberId={session.member.memberId} />} />
      <Route path="/quiz/:sessionId/result" element={<QuizResultPage />} />
      <Route path="/reviews" element={<LearningReviewsPage />} />
      <Route path="/concepts" element={session && <ConceptsPage token={session.token} />} />
      <Route path="/concepts/:conceptId" element={session && <ConceptDetailPage token={session.token} memberId={session.member.memberId} />} />
      <Route path="/statistics" element={session && <StatisticsPage token={session.token} />} />
      <Route path="/settings" element={session && <SettingsPage token={session.token} member={session.member} onMemberChange={updateMember} onSignedOut={signedOut} onLogout={logout} />} />
      <Route path="/mycode" element={session && <MyCodePage token={session.token} memberId={session.member.memberId} />} />
    </Route>
    <Route path="/auth/github/result" element={<GitHubOAuthResultPage signedIn={session !== null} />} />
    <Route path="/auth/github/register" element={<GitHubRegistrationPage onSession={(result, member) => acceptSession({ token: result.accessToken, member, expiresAt: Date.now() + result.expiresIn * 1000 })} />} />
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes>
}

export default function App() {
  return <BrowserRouter><AppRoutes /></BrowserRouter>
}
