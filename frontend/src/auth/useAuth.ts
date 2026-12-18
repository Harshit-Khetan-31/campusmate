import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { hasToken, setToken } from '../api/client'
import { getMe } from '../api/endpoints'
import type { AuthResult } from '../api/types'

/** Signed-in state: the JWT lives in memory + sessionStorage (client.ts); the user comes from GET /me. */
export function useAuth() {
  const qc = useQueryClient()
  const navigate = useNavigate()
  const me = useQuery({ queryKey: ['me'], queryFn: getMe, enabled: hasToken(), retry: false })

  const signIn = (r: AuthResult) => {
    setToken(r.token)
    qc.clear()
    qc.setQueryData(['me'], r.user)
  }
  const signOut = () => {
    setToken(null)
    qc.clear()
    navigate('/')
  }
  return { user: me.data, loading: hasToken() && me.isLoading, error: me.error, signIn, signOut }
}
