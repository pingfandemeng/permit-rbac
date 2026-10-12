import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getToken } from './auth'

export async function downloadFile(url, params, filename) {
  const token = getToken()
  const res = await axios.get(url, {
    params,
    responseType: 'blob',
    timeout: 120000,
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  const blob = res.data
  const type = blob && blob.type ? blob.type : ''
  if (type.includes('json')) {
    const text = await blob.text()
    let json = {}
    try {
      json = JSON.parse(text)
    } catch (e) {
      json = { msg: '导出失败' }
    }
    ElMessage.error(json.msg || '导出失败')
    return Promise.reject(json)
  }
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(link.href)
}
