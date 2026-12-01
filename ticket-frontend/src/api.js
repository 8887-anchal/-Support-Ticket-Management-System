const API = import.meta.env.VITE_API_URL || (import.meta.env.DEV ? 'http://localhost:8081/api' : '')
const SESSION_KEY = 'relay-session'

export const STATUSES = ['OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED']
export const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'URGENT']
export const CATEGORIES = ['Account access', 'Billing', 'Technical issue', 'Product question', 'Other']

let refreshInFlight = null
let sessionListener = null

export function setSessionListener(listener) {
  sessionListener = listener
}

export function loadSession() {
  try {
    return JSON.parse(localStorage.getItem(SESSION_KEY) || 'null')
  } catch {
    return null
  }
}

export function saveSession(session) {
  if (session) {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session))
  } else {
    localStorage.removeItem(SESSION_KEY)
  }
  if (sessionListener) {
    sessionListener(session)
  }
}

function validateApiUrl() {
  if (!API) {
    throw new Error('The API URL is not configured. Set VITE_API_URL in Vercel to your public HTTPS backend URL ending in /api.')
  }
  const apiUrl = new URL(API)
  if (!import.meta.env.DEV && ['localhost', '127.0.0.1', '::1'].includes(apiUrl.hostname)) {
    throw new Error('Vercel cannot reach localhost. Set VITE_API_URL to your public HTTPS backend URL ending in /api.')
  }
  if (!import.meta.env.DEV && apiUrl.protocol !== 'https:') {
    throw new Error('The deployed API URL must use HTTPS.')
  }
}

async function refreshSession() {
  if (refreshInFlight) return refreshInFlight
  const current = loadSession()
  if (!current?.refreshToken) return null

  refreshInFlight = (async () => {
    try {
      const response = await fetch(`${API}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      })
      if (!response.ok) {
        saveSession(null)
        return null
      }
      const nextSession = await response.json()
      saveSession(nextSession)
      return nextSession
    } catch {
      return null
    } finally {
      refreshInFlight = null
    }
  })()

  return refreshInFlight
}

async function parseError(response) {
  const body = await response.json().catch(() => ({}))
  if (body.fieldErrors) {
    const firstFieldError = Object.values(body.fieldErrors)[0]
    if (firstFieldError) return firstFieldError
  }
  return body.message || body.error || `Request failed (${response.status})`
}

export async function apiRequest(path, options = {}, { auth = true, retryOn401 = true } = {}) {
  validateApiUrl()
  const session = auth ? loadSession() : null
  const token = session?.token

  const response = await fetch(`${API}${path}`, {
    ...options,
    headers: {
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...(auth && token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  })

  if (response.status === 401 && auth && retryOn401 && session?.refreshToken) {
    const nextSession = await refreshSession()
    if (nextSession?.token) {
      return apiRequest(path, options, { auth: true, retryOn401: false })
    }
  }

  if (!response.ok) {
    throw new Error(await parseError(response))
  }
  if (response.status === 204) return null
  return response.json()
}

export async function downloadTicketsCsv(params) {
  validateApiUrl()
  let session = loadSession()
  if (!session?.token) throw new Error('Authentication required')

  let response = await fetch(`${API}/tickets/export?${params}`, {
    headers: { Authorization: `Bearer ${session.token}` },
  })
  if (response.status === 401 && session.refreshToken) {
    session = await refreshSession()
    if (session?.token) {
      response = await fetch(`${API}/tickets/export?${params}`, {
        headers: { Authorization: `Bearer ${session.token}` },
      })
    }
  }
  if (!response.ok) {
    throw new Error(await parseError(response))
  }
  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = 'support-tickets.csv'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}
