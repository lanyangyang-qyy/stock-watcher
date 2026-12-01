const get = (url) => fetch(url).then((r) => r.json())

export const get = get
export const fetchQuotes = () => get('/api/quotes')
export const fetchAnalysis = () => get('/api/analysis')
