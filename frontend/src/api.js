export const get = (url) => fetch(url).then((r) => r.json())

export const post = (url, body) => fetch(url, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body)
}).then((r) => r.json())

export const fetchQuotes = (codes) => get(`/api/quotes${codes ? `?codes=${codes}` : ''}`)
export const fetchAnalysis = () => get('/api/analysis')
