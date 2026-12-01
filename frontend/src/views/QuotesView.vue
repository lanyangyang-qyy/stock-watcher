<template>
  <div class="page">
    <van-notice-bar left-icon="volume-o" :text="notice" />

    <div class="card-title">📈 指数行情</div>
    <van-loading v-if="loading && !quotes.length" />
    <div v-for="q in indices" :key="q.code" class="stock-row">
      <div>
        <span class="stock-name">{{ q.name }}</span>
        <span class="stock-code">{{ q.code }}</span>
      </div>
      <div class="stock-right">
        <div class="stock-price" :class="cls(q.changePct)">{{ q.price.toFixed(2) }}</div>
        <div class="stock-sub" :class="cls(q.changePct)">{{ fmtPct(q.changePct) }}</div>
      </div>
    </div>

    <div class="card-title">⭐ 我的观察池</div>
    <van-empty v-if="!stocks.length && !loading" description="暂无数据，请确认后端已启动" />
    <div v-for="q in stocks" :key="q.code" class="stock-row">
      <div>
        <span class="stock-name">{{ q.name }}</span>
        <span class="stock-code">{{ q.code }}</span>
      </div>
      <div class="stock-right">
        <div class="stock-price" :class="cls(q.changePct)">{{ q.price.toFixed(2) }}</div>
        <div class="stock-sub" :class="cls(q.changePct)">{{ fmtPct(q.changePct) }}</div>
      </div>
    </div>

    <div style="margin-top: 16px">
      <van-button size="small" block plain type="primary" @click="load" :loading="loading">
        刷新行情
      </van-button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { fetchQuotes } from '../api'

const loading = ref(false)
const quotes = ref([])
const notice = ref('数据可能延迟，仅供参考，不构成投资建议')

const indices = computed(() => quotes.value.filter((q) => ['sh000001', 'sz399001', 'sz399006', 'sh000688'].includes(q.code)))
const stocks = computed(() => quotes.value.filter((q) => !['sh000001', 'sz399001', 'sz399006', 'sh000688'].includes(q.code)))

const cls = (pct) => (pct > 0 ? 'up' : pct < 0 ? 'down' : 'flat')
const fmtPct = (pct) => `${pct > 0 ? '+' : ''}${pct.toFixed(2)}%`

async function load() {
  loading.value = true
  try {
    const data = await fetchQuotes()
    quotes.value = data.quotes || []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
