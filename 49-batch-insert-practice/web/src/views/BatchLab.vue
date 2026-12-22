<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="同一份数据三种批量插入方式实测对比。预期：JDBC_BATCH ≈ FOREACH ≫ LOOP（数量级差距）。重点卡片讲清 rewriteBatchedStatements 与分批提交取舍。" />

    <div class="toolbar">
      <el-radio-group v-model="count">
        <el-radio-button :value="5000">5000 条</el-radio-button>
        <el-radio-button :value="10000">1 万条</el-radio-button>
        <el-radio-button :value="30000">3 万条</el-radio-button>
      </el-radio-group>
      <el-button type="primary" :loading="running" @click="onBenchmark">跑完整对比</el-button>
      <el-button size="small" @click="loadStats">刷新结果</el-button>
    </div>

    <el-table :data="rows" v-loading="running" border>
      <el-table-column label="方式" width="150">
        <template #default="{ row }">
          <el-tag :type="row.tagType" size="small">{{ row.mode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="rows" label="条数" width="110" :formatter="fmtNum" />
      <el-table-column prop="costMs" label="耗时(ms)" width="120" :formatter="fmtNum" />
      <el-table-column prop="rowsPerSecond" label="条/秒" :formatter="fmtNum" />
      <el-table-column label="vs LOOP" width="120">
        <template #default="{ row }">
          <b v-if="row.vsLoop">{{ row.vsLoop }}×</b>
          <span v-else class="muted">基准</span>
        </template>
      </el-table-column>
      <el-table-column label="原理" min-width="320">
        <template #default="{ row }">{{ row.desc }}</template>
      </el-table-column>
    </el-table>

    <el-row :gutter="12" class="cards">
      <el-col :span="12">
        <el-card shadow="never">
          <template #header><b>rewriteBatchedStatements（本章核心参数）</b></template>
          <p class="desc">MySQL 驱动默认 <code>false</code>：此时 JdbcTemplate.batchUpdate 只是把逐条
            execute 攒在客户端，<b>发送时仍一条条发</b>——跟 LOOP 一样慢。</p>
          <p class="desc">URL 加 <code>rewriteBatchedStatements=true</code> 后，驱动才把 batch
            <b>重写成多值 INSERT 一次发送</b>。「开了 batch 还是慢」的经典原因就是漏了这个参数
            （本工程 yml 已配，并有测试锁定防回归）。</p>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <template #header><b>分批提交的取舍</b></template>
          <ul class="desc-list">
            <li><b>全量单事务</b>（本章默认）：redo 集中、锁持有久、回滚粒度=全量；万级合适</li>
            <li><b>子批事务</b>（每 1000 条 commit）：回滚粒度=子批；百万级推荐，代价是子批间无原子性</li>
            <li><b>逐条自动提交</b>：redo 最碎、往返最多，基本不用</li>
          </ul>
        </el-card>
      </el-col>
    </el-row>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { runBenchmark, getBenchStats } from '../api/batchlab'

const count = ref(10000)
const running = ref(false)
const rows = ref([])

const descs = {
  LOOP: '循环单条 insert：N 次网络往返 + N 次语句解析——万级秒级',
  FOREACH: 'foreach 拼多值 INSERT，500 条/段：单 SQL 多值，受 max_allowed_packet 限制',
  JDBC_BATCH: 'JdbcTemplate.batchUpdate，1000 条/子批：rewriteBatchedStatements=true 时驱动重写为多值 INSERT'
}
const tagTypes = { LOOP: 'danger', FOREACH: 'warning', JDBC_BATCH: 'success' }

function fmtNum(row, col, v) {
  return v == null ? '-' : Number(v).toLocaleString()
}

function toRows(stats) {
  if (!stats) return []
  const loopCost = stats.loop?.costMs || 1
  return ['loop', 'foreach', 'jdbcBatch'].map(key => {
    const r = stats[key]
    if (!r) return null
    const mode = r.mode
    return {
      mode,
      rows: r.rows,
      costMs: r.costMs,
      rowsPerSecond: r.rowsPerSecond,
      vsLoop: mode === 'LOOP' ? null : Math.max(1, Math.round(loopCost / Math.max(1, r.costMs))),
      tagType: tagTypes[mode],
      desc: descs[mode]
    }
  }).filter(Boolean)
}

async function onBenchmark() {
  running.value = true
  try {
    const stats = await runBenchmark(count.value)
    rows.value = toRows(stats)
    ElMessage.success('对比完成（每次实测前自动 TRUNCATE 对齐环境）')
  } finally {
    running.value = false
  }
}

async function loadStats() {
  rows.value = toRows(await getBenchStats())
}

onMounted(loadStats)
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 15px; }
.muted { color: #909399; }
.cards { margin-top: 15px; }
.desc { color: #606266; font-size: 13px; line-height: 1.7; margin: 4px 0; }
.desc code { background: #f0f0f0; padding: 1px 5px; border-radius: 3px; }
.desc-list { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.8; }
</style>
