<template>
  <div class="page">
    <van-notice-bar left-icon="volume-o" color="#1989fa" background="#e8f3ff" :text="notice" />

    <!-- 指数平铺（flex 布局） -->
    <div class="index-flex">
      <div v-for="q in indices" :key="q.code" class="index-tile" :class="tileCls(q.changePct)">
        <div class="tile-name">{{ q.name }}</div>
        <div class="tile-price">{{ q.price.toFixed(2) }}</div>
        <div class="tile-pct">{{ fmtPct(q.changePct) }}</div>
      </div>
    </div>

    <!-- 观察池 -->
    <div class="section-head">
      <span class="section-title">⭐ 我的观察池 <span class="section-sub">{{ stocks.length }} 只</span></span>
      <van-button size="mini" type="primary" icon="plus" round @click="openAdd">添加</van-button>
    </div>

    <van-empty v-if="!stocks.length && !loading" description="观察池为空，点右上角「添加」" />
    <div v-for="q in stocks" :key="q.code" class="stock-card">
      <div class="stock-left">
        <div class="stock-line1">
          <span class="stock-name">{{ q.name }}</span>
          <span class="stock-code">{{ q.tencentCode }}</span>
        </div>
        <div class="stock-line2">成交额 {{ (q.amount / 10000).toFixed(1) }}亿 · 高 {{ q.high.toFixed(2) }} · 低 {{ q.low.toFixed(2) }}</div>
      </div>
      <div class="stock-right">
        <svg v-if="sparks[q.tencentCode]" width="80" height="28" viewBox="0 0 80 28">
          <polyline :points="sparkPoints(sparks[q.tencentCode])" fill="none"
            :stroke="q.changePct >= 0 ? '#ee0a24' : '#07c160'" stroke-width="1.5" />
        </svg>
        <div v-else style="height: 28px"></div>
        <div class="stock-price" :class="cls(q.changePct)">{{ q.price.toFixed(2) }}</div>
        <div class="pct-pill" :class="pill(q.changePct)">{{ fmtPct(q.changePct) }}</div>
      </div>
      <van-icon name="cross" class="del-icon" @click="delCode(q.tencentCode)" />
    </div>

    <div style="margin-top: 14px">
      <van-button size="small" block plain type="primary" icon="replay" :loading="loading" @click="load">
        手动刷新 · {{ updateTime }}
      </van-button>
    </div>

    <!-- 添加：右侧抽屉 + 模糊搜索 -->
    <van-popup :show="showAdd" position="right" :style="{ width: '78%', maxWidth: '420px', height: '100%' }" @close="showAdd = false">
      <div class="drawer">
        <div class="drawer-head">
          <span class="drawer-title">搜索股票</span>
          <van-icon name="cross" class="drawer-close" @click="showAdd = false" />
        </div>
        <van-search v-model="input" placeholder="代码 / 名称 / 拼音" class="compact-search" @update:model-value="onSearch" />

        <div v-if="!input && recent.length" class="recent">
          <div class="recent-head">最近搜索 <span class="recent-clear" @click="clearRecent">清空</span></div>
          <div v-for="r in recent" :key="r.tencentCode" class="search-row" :class="{ disabled: inPool(r.tencentCode) }" @click="addSearched(r)">
            <van-tag :type="r.tencentCode.startsWith('sh') ? 'danger' : 'primary'" plain size="small">{{ r.marketTag }}</van-tag>
            <span class="s-name">{{ r.name }}</span>
            <span class="s-code">{{ r.code }}</span>
            <span v-if="inPool(r.tencentCode)" class="added-mark">已添加</span>
          </div>
        </div>

        <div v-else-if="!input" class="search-hint">输入代码 / 名称 / 拼音简拼<br />（如 000859、茅台、gfxc）</div>

        <div v-if="input">
          <van-loading v-if="searching" style="padding: 16px" />
          <van-empty v-else-if="!results.length" description="没有匹配结果" image="search" />
          <div v-for="r in results" :key="r.tencentCode" class="search-row" :class="{ disabled: inPool(r.tencentCode) }" @click="addSearched(r)">
            <van-tag :type="r.tencentCode.startsWith('sh') ? 'danger' : 'primary'" plain size="small">{{ r.marketTag }}</van-tag>
            <span class="s-name">{{ r.name }}</span>
            <span class="s-code">{{ r.code }}</span>
            <span v-if="inPool(r.tencentCode)" class="added-mark">已添加</span>
          </div>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { get, post } from '../api'
import { showFailToast, showSuccessToast } from 'vant'

const INDEX_CODES = ['sh000001', 'sz399001', 'sz399006', 'sh000688']
const DEFAULT_POOL = ['sz000859', 'sz003038', 'sz002180', 'sz002840']
const LS_KEY = 'watch_pool_codes'

const loading = ref(false)
const quotes = ref([])
const showAdd = ref(false)
const input = ref('')
const searching = ref(false)
const results = ref([])
const recent = ref(JSON.parse(localStorage.getItem('recent_search') || '[]'))
const updateTime = ref('--')
const notice = ref('数据可能延迟，仅供参考，不构成投资建议')
let timer = null
let searchTimer = null

// 观察池代码：服务端持久化（data/pool.json），localStorage 仅作缓存兜底
const poolCodes = ref(JSON.parse(localStorage.getItem(LS_KEY) || 'null') || [...DEFAULT_POOL])
function savePool() {
  localStorage.setItem(LS_KEY, JSON.stringify(poolCodes.value))
  post('/api/pool', { codes: poolCodes.value }) // 同步到后端，换浏览器/设备不丢
}

// 启动时优先从后端读取（后端没有记录再用本地缓存/默认值）
async function loadPool() {
  try {
    const data = await get('/api/pool')
    if (data.codes && data.codes.length) {
      poolCodes.value = data.codes
      localStorage.setItem(LS_KEY, JSON.stringify(poolCodes.value))
    }
  } catch { /* 后端不可用时用本地缓存 */ }
}

const allCodes = computed(() => [...INDEX_CODES, ...poolCodes.value])
const indices = computed(() => quotes.value.filter((q) => INDEX_CODES.includes(q.tencentCode)))
const stocks = computed(() => quotes.value.filter((q) => poolCodes.value.includes(q.tencentCode)))

const cls = (pct) => (pct > 0 ? 'up' : pct < 0 ? 'down' : 'flat')
const fmtPct = (pct) => `${pct > 0 ? '+' : ''}${pct.toFixed(2)}%`
const pill = (pct) => (pct > 0 ? 'pill-up' : pct < 0 ? 'pill-down' : 'pill-flat')
const tileCls = (pct) => (pct > 0 ? 'tile-up' : pct < 0 ? 'tile-down' : 'tile-flat')

function openAdd() {
  input.value = ''
  results.value = []
  showAdd.value = true
}

const inPool = (code) => poolCodes.value.includes(code)

// 模糊搜索（300ms 防抖）
function onSearch(val) {
  clearTimeout(searchTimer)
  const kw = (val || '').trim()
  if (!kw) {
    results.value = []
    searching.value = false
    return
  }
  searching.value = true
  searchTimer = setTimeout(async () => {
    try {
      const data = await get(`/api/search?q=${encodeURIComponent(kw)}`)
      // 保持最新请求的结果（防抖后仍可能乱序返回）
      if (kw === input.value.trim()) {
        results.value = data.items || []
        searching.value = false
      }
    } catch {
      searching.value = false
    }
  }, 300)
}

// 搜索结果一键加入观察池（整行点击，已添加的行忽略）
async function addSearched(r) {
  if (poolCodes.value.includes(r.tencentCode)) return
  // 先校验行情有效性
  const data = await get(`/api/quotes?codes=${r.tencentCode}`)
  const hit = (data.quotes || []).find((q) => q.tencentCode === r.tencentCode)
  if (!hit) {
    showFailToast('该标的暂无行情数据')
    return
  }
  poolCodes.value.push(r.tencentCode)
  savePool()
  showSuccessToast(`已添加 ${r.name}`)
  load()

  // 记录最近搜索（最多10条）
  recent.value = [r, ...recent.value.filter((x) => x.tencentCode !== r.tencentCode)].slice(0, 10)
  localStorage.setItem('recent_search', JSON.stringify(recent.value))
}

function clearRecent() {
  recent.value = []
  localStorage.setItem('recent_search', '[]')
}

function delCode(code) {
  poolCodes.value = poolCodes.value.filter((c) => c !== code)
  savePool()
  showSuccessToast('已移除')
  load()
}

async function load() {
  loading.value = true
  try {
    const data = await get(`/api/quotes?codes=${allCodes.value.join(',')}`)
    quotes.value = data.quotes || []
    updateTime.value = new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })

    // 走势线异步加载：不阻塞行情渲染
    const codes = stocks.value.map((q) => q.tencentCode)
    if (codes.length) {
      get(`/api/sparkline?codes=${codes.join(',')}`).then((sp) => { sparks.value = sp })
    }
  } finally {
    loading.value = false
  }
}

const sparks = ref({})

// 收盘价序列 → SVG 折线坐标
function sparkPoints(closes) {
  if (!closes || closes.length < 2) return ''
  const w = 80, h = 26, pad = 2
  const min = Math.min(...closes), max = Math.max(...closes)
  const span = max - min || 1
  return closes
    .map((c, i) => {
      const x = pad + (i / (closes.length - 1)) * (w - pad * 2)
      const y = h - pad - ((c - min) / span) * (h - pad * 2)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')
}

onMounted(async () => {
  await loadPool() // 先取服务端观察池，再查行情
  load()
  timer = setInterval(load, 60000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
/* 指数平铺：flex 布局 */
.index-flex { display: flex; gap: 8px; }
.index-tile {
  flex: 1;
  border-radius: 12px;
  padding: 10px 6px;
  text-align: center;
  color: #fff;
}
.tile-up { background: linear-gradient(160deg, #e05555, #c0392b); }
.tile-down { background: linear-gradient(160deg, #3bb273, #0a8f56); }
.tile-flat { background: linear-gradient(160deg, #909399, #6b6e75); }
.tile-name { font-size: 12px; opacity: 0.92; }
.tile-price { font-size: 16px; font-weight: 700; margin: 3px 0; }
.tile-pct { font-size: 11px; font-weight: 600; opacity: 0.95; }

.section-head { display: flex; justify-content: space-between; align-items: center; margin: 16px 2px 10px; }
.section-title { font-size: 15px; font-weight: 700; }
.section-sub { font-size: 11px; color: #969799; font-weight: 400; }

.stock-card {
  position: relative;
  background: #fff;
  border-radius: 12px;
  padding: 12px 34px 12px 14px;
  margin-bottom: 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
}
.del-icon {
  position: absolute;
  right: 10px;
  top: 8px;
  color: #c8c9cc;
  font-size: 14px;
}
.del-icon:active { color: #ee0a24; }
.stock-line1 { display: flex; align-items: center; }
.stock-name { font-size: 15px; font-weight: 700; }
.stock-code { font-size: 11px; color: #969799; margin-left: 6px; }
.stock-line2 { font-size: 11px; color: #969799; margin-top: 4px; }
.stock-right { text-align: right; }
.stock-price { font-size: 17px; font-weight: 700; }

/* 右侧抽屉 */
.drawer { padding: 12px 10px; height: 100%; box-sizing: border-box; background: #fff; }
.drawer-head { display: flex; justify-content: space-between; align-items: center; padding: 0 4px 6px; }
.drawer-title { font-size: 15px; font-weight: 700; }
.drawer-close { font-size: 16px; color: #969799; }

/* 紧凑搜索框 */
.compact-search { padding: 4px 8px; }
.compact-search :deep(.van-search__content) { border-radius: 6px; }
.compact-search :deep(.van-field__control) { font-size: 13px; height: 26px; }

.recent-head { font-size: 11px; color: #969799; padding: 6px 4px; }
.recent-clear { float: right; color: #1989fa; }
.search-hint { color: #969799; font-size: 12px; padding: 24px 4px; text-align: center; line-height: 1.8; }

.search-row {
  display: flex; align-items: center; gap: 8px;
  padding: 8px 6px; border-bottom: 1px solid #f5f6f7;
  cursor: pointer; border-radius: 6px;
  transition: background 0.15s;
}
.search-row:hover { background: #f5f7fa; }
.search-row:active { background: #eef3ff; }
.search-row.disabled { opacity: 0.45; cursor: default; }
.s-name { font-size: 13px; font-weight: 600; }
.s-code { font-size: 11px; color: #969799; }
.added-mark { margin-left: auto; font-size: 11px; color: #969799; }

.pct-pill { font-size: 11px; font-weight: 600; border-radius: 20px; padding: 2px 8px; display: inline-block; margin-top: 3px; }
.pill-up { color: #ee0a24; background: #ffe9e9; }
.pill-down { color: #07c160; background: #e8f9ef; }
.pill-flat { color: #969799; background: #f2f3f5; }
</style>
