import { useState } from 'react'

export default function HealthPage() {
  const [isChecking, setIsChecking] = useState(false)
  const [message, setMessage] = useState('')

  async function checkHealth() {
    setIsChecking(true)
    setMessage('백엔드 응답을 확인하는 중입니다.')

    try {
      const response = await fetch('/api/v1/health')
      if (!response.ok) throw new Error(`HTTP ${response.status}`)

      const health = await response.json()
      if (health?.status !== 'UP') throw new Error('예상과 다른 응답')

      setMessage('백엔드 연결 성공 (UP)')
    } catch (error) {
      const detail = error instanceof Error ? ` (${error.message})` : ''
      setMessage(`백엔드 연결을 확인할 수 없습니다${detail}.`)
    } finally {
      setIsChecking(false)
    }
  }

  return (
    <main className="mx-auto max-w-lg space-y-4 p-6">
      <h1 className="text-xl font-semibold">백엔드 연결 확인</h1>
      <button
        type="button"
        className="rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50"
        disabled={isChecking}
        onClick={checkHealth}
      >
        연결 확인
      </button>
      <p role="status">{message}</p>
    </main>
  )
}
