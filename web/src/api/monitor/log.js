import request from '@/utils/request'

export function listLoginLog(query) {
  return request({ url: '/api/monitor/loginlog', method: 'get', params: query })
}

export function listOperLog(query) {
  return request({ url: '/api/monitor/operlog', method: 'get', params: query })
}

export function listOnline(query) {
  return request({ url: '/api/monitor/online', method: 'get', params: query })
}

export function forceLogout(userId) {
  return request({ url: `/api/monitor/online/${userId}`, method: 'delete' })
}

export function cleanLoginLog() {
  return request({ url: '/api/monitor/loginlog', method: 'delete' })
}

export function cleanOperLog() {
  return request({ url: '/api/monitor/operlog', method: 'delete' })
}

export function getServerInfo() {
  return request({ url: '/api/monitor/server', method: 'get' })
}
