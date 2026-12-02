// Electron 壳内通过 preload 注入 window.ELECTRON_API_BASE（本机后端8806）；浏览器/PWA 环境为空串（同源）
export const API_BASE = window.ELECTRON_API_BASE || ''

export const get = (url) => fetch(API_BASE + url).then((r) => r.json())

export const post = (url, body) => fetch(API_BASE + url, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body)
}).then((r) => r.json())

export const fetchQuotes = (codes) => get(`/api/quotes${codes ? `?codes=${codes}` : ''}`)
export const fetchAnalysis = () => get('/api/analysis')
