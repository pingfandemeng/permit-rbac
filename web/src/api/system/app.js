import request from '@/utils/request'

export function listApp(query) {
  return request({ url: '/api/system/app', method: 'get', params: query })
}

export function addApp(data) {
  return request({ url: '/api/system/app', method: 'post', data })
}

export function updateApp(data) {
  return request({ url: '/api/system/app', method: 'put', data })
}

export function resetAppSecret(id) {
  return request({ url: `/api/system/app/${id}/secret`, method: 'put' })
}

export function deleteApp(id) {
  return request({ url: `/api/system/app/${id}`, method: 'delete' })
}

export function appStats(id, days = 7) {
  return request({ url: `/api/system/app/${id}/stats`, method: 'get', params: { days } })
}
