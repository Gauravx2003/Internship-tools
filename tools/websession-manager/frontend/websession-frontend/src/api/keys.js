import client from '@/api/client.js'

export async function generateKey(payload) {
  const response = await client.post('/keys/generate', payload)

  return response.data
}
