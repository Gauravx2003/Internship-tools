import client from './client'

export async function getHosts() {
  const response = await client.get('/hosts/')

  return response.data
}

export async function getHost(id) {
  const response = await client.get(`/hosts/${id}`)

  return response.data
}

export async function createHost(payload) {
  const response = await client.post('/hosts/', payload)

  return response.data
}

export async function updateHost(id, payload) {
  const response = await client.put(`/hosts/${id}`, payload)

  return response.data
}

export async function deleteHost(id) {
  const response = await client.delete(`/hosts/${id}`)

  return response.data
}
