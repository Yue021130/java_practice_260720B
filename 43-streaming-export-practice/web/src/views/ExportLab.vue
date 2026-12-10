<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="三种导出方式对照：naive 全量加载（反面，5 万行保护上限）/ paged 分页循环（深分页越翻越慢）/ stream 游标流式（内存恒定，推荐）。先「生成数据」再对比导出。" />

    <!-- 数据准备 -->
    <div class="section">
      <h4>① 数据准备（分批插入）</h4>
      <div class="toolbar">
        <el-radio-group v-model="genCount">
          <el-radio-button :value="10000">1 万条</el-radio-button>
          <el-radio-button :value="100000">10 万条</el-radio-button>
          <el-radio-button :value="500000">50 万条</el-radio-button>
        </el-radio-group>
        <el-button type="primary" :loading="generating" @click="onGenerate">生成数据</el-button>
        <span v-if="genJobId" class="gen-progress">已插入 {{ genInserted | fmt }} 条
          <template v-if="genFinished">（完成）</template>
        </span>
      </div>
    </div>

    <!-- 三种导出方式 -->
    <div class="section">
      <h4>② 导出对比</h4>
      <div class="mode-grid">
        <div v-for="mode in modes" :key="mode.key" class="mode-card">
          <div class="mode-title">
            <el-tag :type="mode.tagType" size="small">{{ mode.tag }}</el-tag>
            <b>{{ mode.name }}</b>
          </div>
          <p class="mode-desc">{{ mode.desc }}</p>
          <el-button size="small" :type="mode.btnType" :loading="downloading === mode.key"
                     @click="onDownload(mode.key)">
            {{ downloading === mode.key ? '导出中（流式期间请勿刷新）' : '导出 CSV' }}
          </el-button>
        </div>
      </div>
      <el-button size="small" class="refresh" @click="loadStats">刷新统计</el-button>
    </div>

    <!-- 对比表 -->
    <div class="section">
      <h4>③ 耗时 / 峰值内存对比</h4>
      <el-table :data="statsRows" border size="small">
        <el-table-column prop="mode" label="方式" width="120">
          <template #default="{ row }">
            <el-tag :type="row.tagType" size="small">{{ row.mode }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="rows" label="行数" :formatter="fmtNum" />
        <el-table-column prop="costMs" label="耗时(ms)" :formatter="fmtNum" />
        <el-table-column prop="peakMb" label="峰值内存增量(MB)" width="180">
          <template #default="{ row }">{{ row.peakMb.toFixed(1) }}</template>
        </el-table-column>
        <el-table-column prop="per10k" label="ms/万条" width="120">
          <template #default="{ row }">{{ row.per10k }}</template>
        </el-table-column>
      </el-table>
      <p class="hint">
        预期结果：naive 峰值内存随总量线性增长（OOM 之源）；paged 峰值恒定但耗时随页码递增
        （深分页 offset 扫描）；stream 峰值恒定且全程匀速——内存 O(批大小)，下载即消费。
        完整原理见「日志」与项目 docs/streaming-export-design.md。
      </p>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getExportStats, generateData, getGenerateProgress, downloadExport } from '../api/export'

const modes = [
  { key: 'naive', name: 'naive 全量加载', tag: '反面教材', tagType: 'danger',
    desc: 'selectList 全表进内存再写。超 5 万行直接拒绝。', btnType: 'danger' },
  { key: 'paged', name: 'paged 分页循环', tag: '中庸', tagType: 'warning',
    desc: '每页 1000 循环 offset 查询。深分页越翻越慢，看后端日志每页耗时递增。', btnType: 'warning' },
  { key: 'stream', name: 'stream 游标流式', tag: '生产推荐', tagType: 'success',
    desc: 'Cursor 逐行拉取逐行写响应流，内存恒定，边查边下载。', btnType: 'success' }
]

const genCount = ref(10000)
const generating = ref(false)
const genJobId = ref('')
const genInserted = ref(0)
const genFinished = ref(false)
const downloading = ref('')
const stats = reactive({ stream: null, paged: null, naive: null })

const statsRows = ref([])

function fmtNum(row, col, v) {
  return v == null ? '-' : Number(v).toLocaleString()
}

async function loadStats() {
  try {
    const data = await getExportStats()
    Object.assign(stats, data || {})
    statsRows.value = ['stream', 'paged', 'naive'].map(key => {
      const r = stats[key]
      if (!r) {
        return { mode: key, rows: null, costMs: null, peakMb: 0, per10k: '-', tagType: 'info' }
      }
      return {
        mode: key,
        rows: r.rows,
        costMs: r.costMs,
        peakMb: r.peakMb,
        per10k: r.rows ? Math.round(r.costMs / (r.rows / 10000)) : '-',
        tagType: key === 'stream' ? 'success' : key === 'paged' ? 'warning' : 'danger'
      }
    })
  } catch (e) {
    // 统计未就绪时忽略
  }
}

async function onGenerate() {
  generating.value = true
  genFinished.value = false
  genInserted.value = 0
  try {
    genJobId.value = await generateData(genCount.value, 'admin')
    ElMessage.success('生成中，进度自动刷新')
    await pollProgress()
  } finally {
    generating.value = false
  }
}

async function pollProgress() {
  while (true) {
    await new Promise(r => setTimeout(r, 1000))
    const p = await getGenerateProgress(genJobId.value)
    genInserted.value = p?.inserted || 0
    if (p?.finished === 1) {
      genFinished.value = true
      ElMessage.success(`生成完成：${genInserted.value} 条`)
      break
    }
  }
}

async function onDownload(mode) {
  downloading.value = mode
  try {
    await downloadExport(mode)
    ElMessage.success('导出完成，统计已更新')
  } catch (e) {
    // naive 超限时后端返回 JSON 错误，blob 场景提示即可
    ElMessage.error('导出失败：' + (e?.message || e))
  } finally {
    downloading.value = ''
    await loadStats()
  }
}

onMounted(loadStats)
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 12px; }
.gen-progress { color: #606266; font-size: 13px; }
.mode-grid { display: flex; gap: 12px; flex-wrap: wrap; }
.mode-card {
  flex: 1; min-width: 240px; border: 1px solid #e4e7ed; border-radius: 6px;
  padding: 12px;
}
.mode-title { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.mode-desc { color: #606266; font-size: 12px; min-height: 32px; margin: 0 0 10px; }
.refresh { margin-top: 10px; }
.hint { color: #909399; font-size: 12px; margin-top: 10px; }
</style>
