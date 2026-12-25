import client from "@/api/client.js";

export async function register(username, password) {

  const response = await client.post('/auth/register', {
    username,
    password
  })

  return response.data
}


export async function login(username, password) {
  const response = await client.post('/auth/login', {
    username,
    password,
  })

  return response.data
}

export async function getCurrentUser() {
  const response = await client.get('/auth/me')

  return response.data
}

export async function refresh() {
  const response = await client.post('/auth/refresh')

  return response.data
}

export async function logout() {
  const response = await client.post('/auth/logout')

  return response.data
}
