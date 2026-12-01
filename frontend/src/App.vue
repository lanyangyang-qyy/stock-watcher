<template>
  <van-config-provider>
    <!-- 行情页 -->
    <QuotesView v-if="active === 0" />
    <!-- 选股页 -->
    <ScreenerView v-else-if="active === 1" />
    <!-- 关于页 -->
    <AboutView v-else />

    <van-tabbar v-model="active" fixed placeholder>
      <van-tabbar-item icon="chart-trending-o">行情</van-tabbar-item>
      <van-tabbar-item icon="filter-o">选股</van-tabbar-item>
      <van-tabbar-item icon="info-o">关于</van-tabbar-item>
    </van-tabbar>
  </van-config-provider>
</template>

<script setup>
import { ref } from 'vue'
import QuotesView from './views/QuotesView.vue'
import ScreenerView from './views/ScreenerView.vue'
import AboutView from './views/AboutView.vue'

const active = ref(0)
</script>
