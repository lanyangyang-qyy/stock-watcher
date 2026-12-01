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

    <!-- 添加弹窗 -->
    <van-popup :show="showAdd" round position="bottom" :style="{ paddingBottom: '24px' }" @close="showAdd = false">
      <div style="padding: 16px">
        <div style="font-weight: 700; margin-bottom: 10px">添加观察标的</div>
        <van-field v-model="input" placeholder="输入代码：sz000859 / sh600519 / 000859 均可" clearable />
        <div style="color: #969799; font-size: 11px; margin: 6px 2px">
          规则：6 开头自动识别沪市(sh)，其余深市(sz)；指数代码亦可添加
        </div>
        <van-button type="primary" block round style="margin-top: 10px" :loading="adding" @click="addCode">
          确认添加
        </van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { get } from '../api'
import { showFailToast, showSuccessToast } from 'vant'

const INDEX_CODES = ['sh000001', 'sz399001', 'sz399006', 'sh000688']
const DEFAULT_POOL = ['sz000859', 'sz003038', 'sz002180', 'sz002840']
const LS_KEY = 'watch_pool_codes'

const loading = ref(false)
const adding = ref(false)
const quotes = ref([])
const showAdd = ref(false)
const input = ref('')
const updateTime = ref('--')
const notice = ref('数据可能延迟，仅供参考，不构成投资建议')
let timer = null

// 观察池代码（localStorage 持久化）
const poolCodes = ref(JSON.parse(localStorage.getItem(LS_KEY) || 'null') || [...DEFAULT_POOL])
const savePool = () => localStorage.setItem(LS_KEY, JSON.stringify(poolCodes.value))

const allCodes = computed(() => [...INDEX_CODES, ...poolCodes.value])
const indices = computed(() => quotes.value.filter((q) => INDEX_CODES.includes(q.tencentCode)))
const stocks = computed(() => quotes.value.filter((q) => poolCodes.value.includes(q.tencentCode)))

const cls = (pct) => (pct > 0 ? 'up' : pct < 0 ? 'down' : 'flat')
const fmtPct = (pct) => `${pct > 0 ? '+' : ''}${pct.toFixed(2)}%`
const pill = (pct) => (pct > 0 ? 'pill-up' : pct < 0 ? 'pill-down' : 'pill-flat')
const tileCls = (pct) => (pct > 0 ? 'tile-up' : pct < 0 ? 'tile-down' : 'tile-flat')

// 输入规范化：去掉前缀后须为6位数字；6开头→sh，其余→sz
function normalize(raw) {
  let c = raw.trim().toLowerCase().replace(/^sh|^sz/, '')
  if (!/^\d{6}$/.test(c)) return null
  return (c.startsWith('6') ? 'sh' : 'sz') + c
}

function openAdd() {
  input.value = ''
  showAdd.value = true
}

async function addCode() {
  const code = normalize(input.value)
  if (!code) {
    showFailToast('格式不对：请输入6位数字代码')
    return
  }
  if (INDEX_CODES.includes(code) || poolCodes.value.includes(code)) {
    showFailToast('该标的已在监控清单中')
    return
  }
  adding.value = true
  try {
    // 校验代码有效性：能取到行情才允许加入
    const data = await get(`/api/quotes?codes=${code}`)
    const hit = (data.quotes || []).find((q) => q.tencentCode === code)
    if (!hit) {
      showFailToast('代码无效或无行情数据')
      return
    }
    poolCodes.value.push(code)
    savePool()
    showAdd.value = false
    showSuccessToast(`已添加 ${hit.name}`)
    await load()
  } finally {
    adding.value = false
  }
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

.pct-pill { font-size: 11px; font-weight: 600; border-radius: 20px; padding: 2px 8px; display: inline-block; margin-top: 3px; }
.pill-up { color: #ee0a24; background: #ffe9e9; }
.pill-down { color: #07c160; background: #e8f9ef; }
.pill-flat { color: #969799; background: #f2f3f5; }
</style>
