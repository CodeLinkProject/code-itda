import { useEffect, useRef, useState } from 'react'

type LoadState<T> = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; data: T }
const loading = { status: 'loading' } as const

export function useActionSignal() {
  const action = useRef<AbortController | null>(null)
  useEffect(() => {
    const controller = new AbortController()
    action.current = controller
    return () => controller.abort()
  }, [])
  return action
}

export function useResource<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [revision, setRevision] = useState(0)
  const [snapshot, setSnapshot] = useState<{
    load: typeof load
    revision: number
    state: LoadState<T>
  } | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    void load(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setSnapshot({ load, revision, state: { status: 'ready', data } })
      },
      (error: unknown) => {
        if (!controller.signal.aborted) setSnapshot({ load, revision, state: { status: 'error', error } })
      },
    )
    return () => controller.abort()
  }, [load, revision])

  const state = snapshot?.load === load && snapshot.revision === revision ? snapshot.state : loading
  return { state, retry: () => setRevision((current) => current + 1) }
}
