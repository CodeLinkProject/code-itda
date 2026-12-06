import { useEffect, useState } from 'react'
import { loadSettings } from '../api/settings'
import type { LearningSettings } from '../api/settings'

// Settings enhance the existing pages: a settings outage must not block learning.
export function useLearningSettings(token: string) {
  const [settings, setSettings] = useState<LearningSettings | null>(null)
  useEffect(() => {
    const controller = new AbortController()
    loadSettings(token, controller.signal).then(value => { if (!controller.signal.aborted) setSettings(value) }).catch(() => {})
    return () => controller.abort()
  }, [token])
  return settings
}
