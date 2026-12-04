<template>
  <div>
    <el-alert type="info" :closable="false" class="tip"
              title="定时任务每 30~60 秒自动执行一次，TaskMonitor 统计每个任务的执行次数、成功率、平均耗时与连续失败次数；其中「数据同步任务」被故意做成随机失败，用于演示连续失败触发告警。" />

    <el-row :gutter="15">
      <el-col :span="4.8" v-for="card in statCards" :key="card.label">
        <el-card class="stat-card">
          <div class="stat-label">{{ card.label }}</div>
          <div class="stat-value" :class="{ danger: card.danger }">{{ card.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="section">
      <template #header>
        <span>任务执行统计（每 5 秒自动刷新）</span>
      </template>
      <el-table :data="taskList" v-loading="loading" stripe>
        <el-table-column prop="name" label="任务名" min-width="160" />
        <el-table-column prop="executions" label="执行次数" width="100" align="center" />
        <el-table-column prop="failures" label="失败次数" width="100" align="center">
          <template #default="{ row }">
            <span :class="{ 'fail-text': row.failures > 0 }">{{ row.failures }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成功率" width="180">
          <template #default="{ row }">
            <el-progress :percentage="Math.round((row.successRate || 0) * 100)"
                         :status="progressStatus(row)" />
          </template>
        </el-table-column>
        <el-table-column label="平均耗时" width="110" align="center">
          <template #default="{ row }">{{ formatMs(row.avgDurationMs) }}</template>
        </el-table-column>
        <el-table-column label="连续失败" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.consecutiveFailures >= 3 ? 'danger' : 'success'">
              {{ row.consecutiveFailures }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近执行时间" min-width="170">
          <template #default="{ row }">{{ row.lastExecutedAt || '—' }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { getTaskStats } from '../api/monitor'

const taskMap = ref({})
const loading = ref(false)
let timer = null

// Map<String, TaskStats> → 带任务名的列表，按任务名排序
const taskList = computed(() =>
  Object.keys(taskMap.value)
    .sort()
    .map((name) => ({ name, ...taskMap.value[name] }))
)

const summary = computed(() => {
  const list = taskList.value
  const totalExecutions = list.reduce((sum, t) => sum + (t.executions || 0), 0)
  const totalFailures = list.reduce((sum, t) => sum + (t.failures || 0), 0)
  const avgRate =
    list.length > 0
      ? list.reduce((sum, t) => sum + (t.successRate || 0), 0) / list.length
      : 0
  const alerting = list.filter((t) => t.consecutiveFailures >= 3).length
  return { total: list.length, totalExecutions, totalFailures, avgRate, alerting }
})

const statCards = computed(() => [
  { label: '任务总数', value: summary.value.total, danger: false },
  { label: '总执行次数', value: summary.value.totalExecutions, danger: false },
  { label: '总失败次数', value: summary.value.totalFailures, danger: summary.value.totalFailures > 0 },
  { label: '平均成功率', value: `${Math.round(summary.value.avgRate * 100)}%`, danger: summary.value.avgRate < 0.8 },
  { label: '有告警的任务', value: summary.value.alerting, danger: summary.value.alerting > 0 }
])

function progressStatus(row) {
  const rate = row.successRate || 0
  if (rate < 0.5) return 'exception'
  if (rate < 0.8) return 'warning'
  return 'success'
}

function formatMs(ms) {
  return ms != null ? `${ms} ms` : '—'
}

async function loadStats() {
  loading.value = true
  try {
    taskMap.value = await getTaskStats()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadStats()
  timer = setInterval(loadStats, 5000)
})

onBeforeUnmount(() => {
  clearInterval(timer)
})
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.stat-card { text-align: center; }
.stat-label { color: #909399; font-size: 13px; margin-bottom: 8px; }
.stat-value { font-size: 24px; font-weight: bold; }
.stat-value.danger { color: #f56c6c; }
.section { margin-top: 15px; }
.fail-text { color: #f56c6c; font-weight: bold; }
</style>
