<template>
  <div class="page">
    <!-- 指数横滑色卡（红涨绿跌底色） -->
    <div class="index-strip">
      <div v-for="q in indices" :key="q.code" class="index-card" :class="cardCls(q.changePct)">
        <div class="index-name">{{ q.name }}</div>
        <div class="index-price">{{ q.price.toFixed(2) }}</div>
        <div class="index-pct">{{ q.changePct > 0 ? '+' : '' }}{{ q.changePct.toFixed(2) }}  {{ fmtPct(q.changePct) }}</div>
      </div>
    </div>

    <!-- 个股列表（表格式） -->
    <div class="stock-table">
      <div class="table-head">
        <span>名称 / 走势</span>
        <span>现价</span>
        <span>当日涨跌</span>
      </div>

      <van-loading v-if="loading && !stocks.length" style="padding: 20px" />
      <van-empty v-else-if="!stocks.length" description="暂无观察池数据，请确认后端已启动" />

      <div v-for="q in stocks" :key="q.code" class="stock-row">
        <div class="cell-info">
          <div class="s-name">{{ q.name }}</div>
          <div class="s-code">{{ q.code }}</div>
          <div class="s-amount">{{ (q.amount / 10000).toFixed(1) }}亿</div>
        </div>
        <div class="cell-spark">
          <svg v-if="sparks[q.tencentCode]" width="90" height="30" viewBox="0 0 90 30">
            <polyline :points="sparkPoints(sparks[q.tencentCode])" fill="none"
              :stroke="q.changePct >= 0 ? '#ee0a24' : '#07c160'" stroke-width="1.5" />
          </svg>
          <div v-else class="s-amount">--</div>
        </div>
        <div class="cell-price">
          <div class="s-price" :class="cls(q.changePct)">{{ q.price.toFixed(2) }}</div>
        </div>
        <div class="cell-pill">
          <span class="badge" :class="badgeCls(q.changePct)">{{ fmtPct(q.changePct) }}</span>
        </div>
      </div>

      <div style="margin-top: 12px">
        <van-button size="small" block plain type="primary" icon="replay" :loading="loading" @click="load">
          刷新
        </van-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { fetchQuotes, get } from '../api'

const loading = ref(false)
const quotes = ref([])
const sparks = ref({})
let timer = null

const INDEX_SET = ['000001', '399001', '399006', '000688'] // 后端返回6位无前缀代码
const indices = computed(() => quotes.value.filter((q) => INDEX_SET.includes(q.code)))
const stocks = computed(() => quotes.value.filter((q) => !INDEX_SET.includes(q.code)))

const cls = (pct) => (pct > 0 ? 'up' : pct < 0 ? 'down' : 'flat')
const fmtPct = (pct) => `${pct > 0 ? '+' : ''}${pct.toFixed(2)}%`
const cardCls = (pct) => (pct > 0 ? 'card-up' : pct < 0 ? 'card-down' : 'card-flat')
const badgeCls = (pct) => (pct > 0 ? 'badge-up' : pct < 0 ? 'badge-down' : 'badge-flat')

const tencentOf = (code) => (code.startsWith('6') ? 'sh' + code : 'sz' + code)

// 走势线：把收盘价序列映射为 SVG 折线坐标
function sparkPoints(closes) {
  if (!closes || closes.length < 2) return ''
  const w = 90, h = 28, pad = 2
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

async function load() {
  loading.value = true
  try {
    const data = await fetchQuotes()
    quotes.value = data.quotes || []

    // 拉观察池个股的迷你走势
    const codes = stocks.value.map((q) => tencentOf(q.code))
    if (codes.length) {
      const sp = await get(`/api/sparkline?codes=${codes.join(',')}`)
      sparks.value = sp
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(load, 60000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
/* 指数横滑色卡 */
.index-strip { display: flex; gap: 8px; overflow-x: auto; padding: 2px 2px 10px; scrollbar-width: none; }
.index-strip::-webkit-scrollbar { display: none; }
.index-card { min-width: 104px; border-radius: 10px; padding: 8px 10px; flex-shrink: 0; }
.card-up { background: #fde8e8; }
.card-down { background: #e6f7ee; }
.card-flat { background: #f2f3f5; }
.index-name { font-size: 12px; font-weight: 600; }
.card-up .index-name { color: #c0392b; }
.card-down .index-name { color: #0a8f56; }
.index-price { font-size: 16px; font-weight: 700; margin: 2px 0; }
.card-up .index-price { color: #ee0a24; }
.card-down .index-price { color: #07c160; }
.card-flat .index-price { color: #323233; }
.index-pct { font-size: 11px; opacity: 0.85; }

/* 个股表格 */
.stock-table { background: #fff; border-radius: 12px; padding: 0 12px; box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05); }
.table-head {
  display: grid; grid-template-columns: 1.2fr 1fr 0.8fr 0.9fr;
  padding: 10px 0 8px; font-size: 11px; color: #969799;
  border-bottom: 1px solid #f0f0f0;
}
.table-head span:nth-child(2), .table-head span:nth-child(3) { text-align: center; }
.table-head span:last-child { text-align: right; }

.stock-row {
  display: grid; grid-template-columns: 1.2fr 1fr 0.8fr 0.9fr;
  align-items: center; padding: 10px 0;
  border-bottom: 1px solid #f5f6f7;
}
.stock-row:last-of-type { border-bottom: none; }
.cell-spark { text-align: center; }
.cell-price { text-align: center; }
.cell-pill { text-align: right; }

.s-name { font-size: 14px; font-weight: 600; }
.s-code { font-size: 10px; color: #969799; }
.s-amount { font-size: 10px; color: #969799; }
.s-price { font-size: 15px; font-weight: 700; }

.badge { font-size: 12px; font-weight: 600; border-radius: 4px; padding: 3px 8px; }
.badge-up { color: #fff; background: #ee0a24; }
.badge-down { color: #fff; background: #07c160; }
.badge-flat { color: #969799; background: #f2f3f5; }
</style>
