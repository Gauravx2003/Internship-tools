// Centralized HTTP client for the WebSession Manager backend.
// Uses same-origin /api/v1/* routes (proxied by Vite in dev) so HttpOnly
// auth cookies (WEBSESSION_ID, WEBSESSION_REFRESH) are sent automatically.

const API_BASE = '/api/v1'

let inMemoryToken = null
let refreshPromise = null
let onUnauthorizedCallback = null

export function setAccessToken(token) {
  inMemoryToken = token || null
}

export function getAccessToken() {
  return inMemoryToken
}

export function setOnUnauthorized(cb) {
  onUnauthorizedCallback = cb
}

export class ApiError extends Error {
  constructor(status, code, message, requestId = '') {
    super(message || 'Request failed')
    this.name = 'ApiError'
    this.status = status
    this.code = code || 'REQUEST_FAILED'
    this.requestId = requestId
  }
}

async function parseJsonSafe(response) {
  const text = await response.text()
  if (!text) return null
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

function buildApiError(response, body) {
  const err = body?.error
  if (err && typeof err === 'object') {
    return new ApiError(
      response.status,
      err.code,
      err.message || `HTTP ${response.status}`,
      err.requestId || '',
    )
  }
  const fallback =
    body?.message || response.statusText || `HTTP ${response.status}`
  return new ApiError(response.status, 'HTTP_ERROR', fallback)
}

async function rawRequest(path, options = {}) {
  const headers = {
    ...(options.headers || {}),
  }

  if (options.body !== undefined && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json'
  }

  if (inMemoryToken && !headers['Authorization']) {
    headers['Authorization'] = `Bearer ${inMemoryToken}`
  }

  return fetch(`${API_BASE}${path}`, {
    method: options.method || 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    credentials: 'include',
  })
}

async function attemptRefresh() {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const res = await fetch(`${API_BASE}/auth/refresh`, {
          method: 'POST',
          credentials: 'include',
        })
        if (!res.ok) {
          setAccessToken(null)
          return false
        }
        const data = await parseJsonSafe(res)
        if (data?.['access.token']) {
          setAccessToken(data['access.token'])
        }
        return true
      } catch {
        setAccessToken(null)
        return false
      } finally {
        refreshPromise = null
      }
    })()
  }
  return refreshPromise
}

export async function request(path, options = {}, { retryOn401 = true } = {}) {
  let response = await rawRequest(path, options)

  if (response.status === 401 && retryOn401) {
    const refreshed = await attemptRefresh()
    if (refreshed) {
      response = await rawRequest(path, options)
    } else if (onUnauthorizedCallback) {
      onUnauthorizedCallback()
    }
  }

  const body = await parseJsonSafe(response)
  if (!response.ok) {
    throw buildApiError(response, body)
  }
  return body
}

// ---------------- Auth API ----------------

export const authApi = {
  async me() {
    return request('/auth/me', { method: 'GET' }, { retryOn401: true })
  },

  async login(username, password) {
    const data = await request(
      '/auth/login',
      {
        method: 'POST',
        body: { username, password },
      },
      { retryOn401: false },
    )
    if (data?.['access.token']) {
      setAccessToken(data['access.token'])
    }
    return data
  },

  async register(username, password) {
    return request(
      '/auth/register',
      {
        method: 'POST',
        body: { username, password },
      },
      { retryOn401: false },
    )
  },

  async logout() {
    try {
      return await request(
        '/auth/logout',
        { method: 'POST' },
        { retryOn401: false },
      )
    } finally {
      setAccessToken(null)
    }
  },
}

// ---------------- Hosts API ----------------

export const hostsApi = {
  list() {
    return request('/hosts/', { method: 'GET' })
  },

  get(id) {
    return request(`/hosts/${id}`, { method: 'GET' })
  },

  create(payload) {
    return request('/hosts/', { method: 'POST', body: payload })
  },

  update(id, payload) {
    return request(`/hosts/${id}`, { method: 'PUT', body: payload })
  },

  remove(id) {
    return request(`/hosts/${id}`, { method: 'DELETE' })
  },
}

// ---------------- Credentials API ----------------

export const credentialsApi = {
  list() {
    return request('/credentials/', { method: 'GET' })
  },

  get(id) {
    return request(`/credentials/${id}`, { method: 'GET' })
  },

  create(payload) {
    return request('/credentials/', { method: 'POST', body: payload })
  },

  update(id, payload) {
    return request(`/credentials/${id}`, { method: 'PUT', body: payload })
  },

  remove(id) {
    return request(`/credentials/${id}`, { method: 'DELETE' })
  },
}

// ---------------- Keys API ----------------

export const keysApi = {
  generate(payload) {
    return request('/keys/generate', { method: 'POST', body: payload })
  },
}
