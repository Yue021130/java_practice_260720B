<template>
  <div class="tasks-page">
    <el-alert type="info" :closable="false" class="page-alert" show-icon>
      <p>任务定义与 cron 表达式存储在数据库中，修改 cron 保存即生效，<b>无需重启服务</b>（动态 Cron）。</p>
      <p>多实例部署时，同一任务通过 <b>Redis 分布式锁</b>保证只有一个实例执行。</p>
      <p>持锁实例崩溃后，锁租约到期<b>自动转移</b>到其他实例，任务自动恢复执行。</p>
    </el-alert>

    <el-card class="task-card" shadow="never">
      <template #header>
        <div class="card-header">
          <span>任务列表</span>
          <span class="poll-tip">每 10 秒自动刷新</span>
        </div>
      </template>
      <el-table :data="tasks" v-loading="loading" stripe>
        <el-table-column prop="taskName" label="任务名" min-width="160" />
        <el-table-column label="Cron 表达式" min-width="260">
          <template #default="{ row }">
            <div class="cron-cell">
              <el-input
                v-model="cronDrafts[row.taskName]"
                size="small"
                placeholder="如 0/10 * * * * ?"
                class="cron-input"
              />
              <el-button
                size="small"
                type="primary"
                :loading="savingCron[row.taskName]"
                @click="onSaveCron(row)"
              >保存</el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="启停" width="80" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled === 1"
              :loading="switching[row.taskName]"
              @change="(val) => onToggleEnabled(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column label="上次执行结果" width="150" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.lastRunResult === 'SUCCESS'" type="success">SUCCESS</el-tag>
            <el-tag v-else-if="row.lastRunResult === 'FAILED'" type="danger">FAILED</el-tag>
            <el-tag v-else-if="row.lastRunResult === 'SKIPPED_BY_LOCK'" type="info">SKIPPED_BY_LOCK</el-tag>
            <el-tag v-else type="info">无记录</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastRunAt" label="上次执行时间" width="170" />
        <el-table-column prop="lastRunInstance" label="最近实例" width="140" show-overflow-tooltip />
        <el-table-column prop="runCount" label="执行次数" width="90" align="center" />
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openRuns(row)">执行历史</el-button>
            <el-button
              size="small"
              type="warning"
              :loading="runningNow[row.taskName]"
              @click="onRunNow(row)"
            >立即执行</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="drill-card" shadow="never">
      <template #header>
        <span>故障转移演练</span>
      </template>
      <p class="drill-desc">
        实例持锁后崩溃 → 锁 lease 约 30 秒过期 → 其他实例/实例恢复后自动接管，无需心跳。
      </p>
      <ol class="drill-steps">
        <li>点击下方按钮，模拟 <b>orderSyncTask</b> 的持锁实例崩溃</li>
        <li>观察任务被锁定约 30 秒：期间点「立即执行」结果会返回 <el-tag size="small" type="info">SKIPPED_BY_LOCK</el-tag></li>
        <li>lease 到期后任务自动恢复执行</li>
      </ol>
      <el-button type="danger" :loading="crashing" @click="onSimulateCrash">
        模拟 orderSyncTask 崩溃
      </el-button>
    </el-card>

    <el-card class="swagger-card" shadow="never">
      <template #header>
        <span>API 文档（springdoc）</span>
      </template>
      <p>
        后端接口基于 springdoc-openapi 自动生成，启动服务后访问
        <el-link type="primary" href="/swagger-ui.html" target="_blank">/swagger-ui.html</el-link>
        可在线调试全部任务调度接口。
      </p>
    </el-card>

    <el-drawer v-model="runsDrawerVisible" :title="`执行历史 - ${currentTaskName}`" size="60%">
      <el-table :data="runLogs" v-loading="runsLoading" stripe>
        <el-table-column prop="startedAt" label="开始时间" width="170" />
        <el-table-column prop="instanceId" label="实例" min-width="140" show-overflow-tooltip />
        <el-table-column label="耗时" width="110" align="center">
          <template #default="{ row }">{{ formatDuration(row) }}</template>
        </el-table-column>
        <el-table-column label="结果" width="100" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.success === 1" type="success">SUCCESS</el-tag>
            <el-tag v-else type="danger">FAILED</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="message" label="消息" min-width="180" show-overflow-tooltip />
      </el-table>
      <el-pagination
        v-model:current-page="runsPage.current"
        v-model:page-size="runsPage.size"
        :total="runsPage.total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        class="runs-pagination"
        @current-change="loadRunLogs"
        @size-change="loadRunLogs"
      />
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listTasks,
  updateCron,
  updateEnabled,
  getRunLogs,
  runNow,
  simulateCrash
} from '../api/task'

const tasks = ref([])
const loading = ref(false)
const cronDrafts = reactive({})
const savingCron = reactive({})
const switching = reactive({})
const runningNow = reactive({})

let pollTimer = null

async function loadTasks() {
  loading.value = true
  try {
    const data = await listTasks()
    tasks.value = data || []
    for (const task of tasks.value) {
      if (!(task.taskName in cronDrafts)) {
        cronDrafts[task.taskName] = task.cronExpression
      }
    }
  } finally {
    loading.value = false
  }
}

async function onSaveCron(row) {
  const cronExpression = (cronDrafts[row.taskName] || '').trim()
  if (!cronExpression) {
    ElMessage.warning('cron 表达式不能为空')
    return
  }
  savingCron[row.taskName] = true
  try {
    await updateCron(row.taskName, cronExpression)
    ElMessage.success('cron 已保存并立即生效')
    cronDrafts[row.taskName] = cronExpression
    row.cronExpression = cronExpression
  } finally {
    savingCron[row.taskName] = false
  }
}

async function onToggleEnabled(row, val) {
  switching[row.taskName] = true
  try {
    await updateEnabled(row.taskName, val)
    row.enabled = val ? 1 : 0
    ElMessage.success(val ? '任务已启用' : '任务已停用')
  } catch (e) {
    // 失败时保持原状
  } finally {
    switching[row.taskName] = false
  }
}

async function onRunNow(row) {
  runningNow[row.taskName] = true
  try {
    await runNow(row.taskName)
    ElMessage.success('已触发执行')
    await loadTasks()
  } finally {
    runningNow[row.taskName] = false
  }
}

const crashing = ref(false)
async function onSimulateCrash() {
  await ElMessageBox.confirm(
    '将模拟 orderSyncTask 的持锁实例崩溃（仅测试环境可用）。确定继续吗？',
    '故障转移演练',
    { type: 'warning', confirmButtonText: '模拟崩溃', cancelButtonText: '取消' }
  )
  crashing.value = true
  try {
    await simulateCrash('orderSyncTask')
    ElMessage.success('已模拟崩溃，任务约 30 秒后自动恢复')
  } finally {
    crashing.value = false
  }
}

const runsDrawerVisible = ref(false)
const runsLoading = ref(false)
const runLogs = ref([])
const currentTaskName = ref('')
const runsPage = reactive({ current: 1, size: 10, total: 0 })

function openRuns(row) {
  currentTaskName.value = row.taskName
  runsPage.current = 1
  runsPage.size = 10
  runsPage.total = 0
  runsDrawerVisible.value = true
  loadRunLogs()
}

async function loadRunLogs() {
  runsLoading.value = true
  try {
    const data = await getRunLogs(currentTaskName.value, {
      current: runsPage.current,
      size: runsPage.size
    })
    runLogs.value = data.records || []
    runsPage.total = data.total || 0
  } finally {
    runsLoading.value = false
  }
}

function formatDuration(row) {
  const start = new Date(row.startedAt)
  const end = new Date(row.finishedAt)
  if (isNaN(start.getTime()) || isNaN(end.getTime())) {
    return '-'
  }
  const ms = end - start
  if (ms < 1000) {
    return `${ms} ms`
  }
  return `${(ms / 1000).toFixed(2)} s`
}

onMounted(() => {
  loadTasks()
  pollTimer = setInterval(loadTasks, 10000)
})

onUnmounted(() => {
  if (pollTimer) {
    clearInterval(pollTimer)
  }
})
</script>

<style scoped>
.tasks-page { padding: 16px; }
.page-alert { margin-bottom: 16px; }
.page-alert p { margin: 2px 0; }
.task-card { margin-bottom: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.poll-tip { font-size: 12px; color: #909399; }
.cron-cell { display: flex; gap: 8px; align-items: center; }
.cron-input { max-width: 200px; }
.drill-card { margin-bottom: 16px; }
.drill-desc { color: #606266; margin-top: 0; }
.drill-steps { color: #606266; padding-left: 20px; line-height: 1.8; }
.runs-pagination { margin-top: 12px; justify-content: flex-end; }
</style>
