import { BrowserRouter, Routes, Route } from 'react-router'
import HealthPage from './pages/HealthPage'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<div>메인 화면</div>} />
        <Route path="/health" element={<HealthPage />} />
        <Route path="/login" element={<div>로그인</div>} />
        <Route path="/quiz" element={<div>문제풀이</div>} />
        <Route path="/concepts" element={<div>개념맵</div>} />
        <Route path="/statistics" element={<div>통계</div>} />
        <Route path="/settings" element={<div>설정</div>} />
      </Routes>
    </BrowserRouter>
  )
}
