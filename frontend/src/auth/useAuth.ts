import { useQuery, useQueryClient } from '@tanstack/react-query'
import { getMe } from '../api/endpoints'
import type { AuthResult } from '../api/types'
import { endLogin, hasToken, startLogin } from './session'

/** Signed-in state: the JWT lives on this device (session.ts); the user comes from GET /me. */
export function useAuth() {
  const qc = useQueryClient()
  const me = useQuery({ queryKey: ['me'], queryFn: getMe, enabled: hasToken(), retry: false })

  const signIn = (r: AuthResult, keep = false) => {
    startLogin(r.token, keep && !r.user.demo)
    qc.clear()
    qc.setQueryData(['me'], r.user)
  }
  const signOut = () => {
    endLogin()
  }
  // fresh = answered by the server in this visit, not a saved copy
  return { user: me.data, fresh: me.isFetched, loading: hasToken() && me.isLoading, error: me.error, signIn, signOut }
}
