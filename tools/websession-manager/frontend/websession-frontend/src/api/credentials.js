import client from './client'

export async function getCredentials() {
  const response = await client.get('/credentials/')

  return response.data
}

export async function getCredential(id) {
  const response = await client.get(`/credentials/${id}`)

  return response.data
}

export async function createCredential(payload) {
  const response = await client.post('/credentials/', payload)

  return response.data
}

export async function updateCredential(id, payload) {
  const response = await client.put(`/credentials/${id}`, payload)

  return response.data
}

export async function deleteCredential(id) {
  const response = await client.delete(`/credentials/${id}`)

  return response.data
}
