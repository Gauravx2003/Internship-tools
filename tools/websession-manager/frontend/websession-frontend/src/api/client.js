import axios from "axios"

const baseURL = import.meta.env.VITE_API_BASE_URL || "http://localhost:8889/api/v1";

const config = {
  baseURL: import.meta.env.VITE_API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
}

const client = axios.create(config)

const refreshClient = axios.create(config)

let refreshPromise = null

let sessionExpiredHandler = null

export function setSessionExpiredHandler(handler) {
  sessionExpiredHandler = handler
}

function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = refreshClient
      .post('/auth/refresh')
      .finally(() => {
        refreshPromise = null
      })
  }

  return refreshPromise
}

client.interceptors.response.use(
  (response) => response,

  async (error) => {
    const originalRequest = error.config

    if (error.response?.status !== 401 || !originalRequest) {
      return Promise.reject(error)
    }

    const excludedEndpoints = [
      '/auth/login',
      '/auth/register',
      '/auth/refresh',
      '/auth/logout',
    ]

    if (
      excludedEndpoints.includes(originalRequest.url)
    ) {
      return Promise.reject(error)
    }

    if (originalRequest._retry) {
      return Promise.reject(error)
    }

    originalRequest._retry = true

    try {
      await refreshAccessToken()
    } catch (err) {

      if (err.response?.status === 401 || err.response?.statusCode === 403) {
        sessionExpiredHandler?.()
      }

      return Promise.reject(err)
    }

    return client(originalRequest)


  },
)

export default client;
