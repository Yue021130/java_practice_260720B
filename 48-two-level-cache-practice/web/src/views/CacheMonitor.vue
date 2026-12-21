<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="缓存监控：L1 命中率（Caffeine recordStats）、L1 容量、失效广播收发计数。双开两个浏览器页面，A 页发广播，B 页 evictReceived 增加——多实例一致性现场。" />

    <div class="stat-row">
      <el-card shadow="never" class="stat">
        <el-statistic title="L1 命中率(%)" :value="stats.l1HitRate ?? 0" />
        <p class="hint">反复查同一商品会趋近 100</p>
      </el-card>
      <el-card shadow="never" class="stat">
        <el-statistic title="L1 当前容量" :value="stats.l1Size ?? 0" />
        <p class="hint">上限 10000；超过后 TinyLFU 淘汰冷数据</p>
      </el-card>
      <el-card shadow="never" class="stat">
        <el-statistic title="已发失效广播" :value="stats.evictPublished ?? 0" />
        <p class="hint">本实例写操作发出</p>
      </el-card>
      <el-card shadow="never" class="stat">
        <el-statistic title="已收失效广播" :value="stats.evictReceived ?? 0" />
        <p class="hint">其他实例写操作触发本实例清 L1</p>
      </el-card>
    </div>

    <div class="toolbar">
      <el-input-number v-model="topN" :min="1" :max="100" style="width: 160px" />
      <el-button type="success" @click="onWarmup">预热热度 TopN 进 L1</el-button>
      <el-button @click="load">刷新</el-button>
      <span class="muted">3 秒自动刷新</span>
    </div>

    <el-card shadow="never" class="principle">
      <template #header><b>热冷分层的原理（本章招牌）</b></template>
      <ul>
        <li>首次访问：L1 miss → Redis → <b>回填 L1</b>（数据开始变热）</li>
        <li>高频访问：L1 反复命中，TinyLFU 把它留在本地（热数据本地缓存）</li>
        <li>低频访问：expireAfterAccess 到期 / 容量淘汰 → 从 L1 自然消失，只剩 Redis（冷数据 Redis）</li>
        <li>「谁该留在本地」由淘汰机制裁决，不是代码写死的——本地内存与数据总量解耦</li>
      </ul>
    </el-card>
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getCacheStats, warmup } from '../api/product'

const stats = ref({})
const topN = ref(20)

async function load() {
  stats.value = await getCacheStats()
}

async function onWarmup() {
  const msg = await warmup(topN.value)
  ElMessage.success(msg)
  await load()
}

let timer
onMounted(() => {
  load()
  timer = setInterval(load, 3000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.stat-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 15px; }
@media (max-width: 1000px) { .stat-row { grid-template-columns: repeat(2, 1fr); } }
.hint { color: #909399; font-size: 12px; margin: 6px 0 0; }
.toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 15px; }
.muted { color: #909399; font-size: 12px; }
.principle ul { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
</style>
