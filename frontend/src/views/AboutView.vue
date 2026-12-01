<template>
  <div class="page">
    <van-cell-group inset title="项目信息">
      <van-cell title="项目" value="stock-watcher" />
      <van-cell title="技术栈" value="Vue3 + Vant / Spring Boot 3" />
      <van-cell title="选股流水线" value="量价初筛→板块共振→KDJ确认→多因子评分" />
      <van-cell title="评分模型" value="四因子加权 + 每日自学习权重" />
    </van-cell-group>

    <van-cell-group inset title="配套能力" style="margin-top: 12px">
      <van-cell title="盯盘快报" value="每5分钟（交易时段）" />
      <van-cell title="收盘复盘" value="15:05" />
      <van-cell title="智能选股" value="15:20" />
      <van-cell title="推送渠道" value="飞书 / 企业微信" />
    </van-cell-group>

    <div style="margin: 16px 4px; color: #969799; font-size: 12px">
      本应用仅做客观数据展示与规则化计算，不构成投资建议。市场有风险，投资需谨慎。
    </div>
  </div>
</template>
