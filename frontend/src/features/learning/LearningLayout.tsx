import { useEffect } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { LearningIcon } from './LearningIcon'
import type { LearningIconName } from './LearningIcon'
import './learning.css'

const navigation: { to: string; label: string; icon: LearningIconName }[] = [
  { to: '/', label: '메인', icon: 'home' },
  { to: '/concepts', label: '개념맵', icon: 'map' },
  { to: '/statistics', label: '통계', icon: 'chart' },
  { to: '/settings', label: '설정', icon: 'settings' },
]

export function LearningLayout() {
  const { pathname } = useLocation()

  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <div className="learning-app">
      <a className="skip-link" href="#learning-main">본문으로 건너뛰기</a>
      <header className="learning-header">
        <div className="learning-header-inner">
          <Link to="/" className="learning-brand" aria-label="코드잇다 메인">
            <span><LearningIcon name="book" size={20} /></span>
            코드잇다
          </Link>
          <Link className="learning-utility" to="/mycode">MyCode</Link>
        </div>
      </header>
      <main id="learning-main" className="learning-main" tabIndex={-1}>
        <Outlet />
      </main>
      <nav className="learning-nav" aria-label="하단 메뉴">
        {navigation.map(({ to, label, icon }) => (
          <NavLink to={to} key={to} end className={({ isActive }) =>
            isActive || (to === '/' && /^\/(quiz|reviews)(\/|$)/.test(pathname)) ? 'nav-selected' : ''
          }>
            <LearningIcon name={icon} size={21} />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
