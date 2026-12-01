<template>
  <div class="page">
    <van-notice-bar v-if="degraded" wrapable :scrollable="false" color="#ed6a0c" background="#fffbe8"
      left-icon="warning-o" :text="degradedNote" />
    <van-cell-group inset>
      <van-cell title="选股市场" :value="marketLabel" />
      <van-cell title="大盘环境" :value="`沪指 ${shIndex}`" />
      <van-cell title="命中 / 确认" :value="`${count} 只 / ✅${confirmedCount} 只`" />
    </van-cell-group>

    <div style="margin: 12px">
      <van-button type="danger" block round :loading="loading" loading-text="三阶段筛选中(约10秒)..." @click="run">
        运行选股（量价→板块→KDJ确认）
      </van-button>
    </div>

    <van-empty v-if="!stocks.length && !loading" description="点击上方按钮运行三阶段选股" />

    <div v-for="(s, i) in stocks" :key="s.code" class="stock-row">
      <div>
        <div>
          <span class="stock-name">{{ i + 1 }}. {{ s.name }}</span>
          <span class="stock-code">{{ s.code }}</span>
          <van-tag v-if="s.confirmed" type="danger" style="margin-left: 4px">✅确认</van-tag>
          <van-tag plain type="primary" style="margin-left: 4px">{{ s.grade }}级 {{ s.score }}分</van-tag>
        </div>
        <div class="stock-sub">
          主力+{{ (s.mainNetFlow / 10000).toFixed(0) }}万 | {{ s.signalSummary }} | {{ s.sectorName }}({{ s.sectorPct > 0 ? '+' : '' }}{{ s.sectorPct.toFixed(1) }}%)
        </div>
        <div class="stock-sub" style="color: #1989fa">{{ s.suggestion }}</div>
      </div>
      <div class="stock-right">
        <div class="stock-price" :class="cls(s.changePct)">{{ s.price.toFixed(2) }}</div>
        <div class="stock-sub" :class="cls(s.changePct)">{{ fmtPct(s.changePct) }}</div>
      </div>
    </div>

    <div style="margin-top: 12px; color: #969799; font-size: 11px; padding: 0 4px">
      ✅确认 = KDJ多头且站上MA5；评分A级≥80/B级≥65。客观条件计算，不构成投资建议。
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { fetchAnalysis } from '../api'

const loading = ref(false)
const stocks = ref([])
const count = ref(0)
const confirmedCount = ref(0)
const shIndex = ref('--')
const marketLabel = ref('深证主板')
const degraded = ref(false)
const degradedNote = ref('')

const cls = (pct) => (pct > 0 ? 'up' : pct < 0 ? 'down' : 'flat')
const fmtPct = (pct) => `${pct > 0 ? '+' : ''}${pct.toFixed(2)}%`

async function run() {
  loading.value = true
  try {
    const data = await fetchAnalysis()
    stocks.value = (data.stocks || []).sort((a, b) => (b.confirmed - a.confirmed) || (b.score - a.score))
    count.value = data.count || 0
    confirmedCount.value = data.confirmedCount || 0
    shIndex.value = data.market?.shIndex?.toFixed(2) || '--'
    marketLabel.value = data.market?.label || '深证主板'
    degraded.value = !!data.degraded
    degradedNote.value = data.degradedNote || ''
  } finally {
    loading.value = false
  }
}
</script>
