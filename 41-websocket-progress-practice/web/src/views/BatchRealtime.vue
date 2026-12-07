<template>
  <div class="batch-realtime">
    <el-card class="form-card">
      <el-form inline :model="form">
        <el-form-item label="批次类型">
          <el-radio-group v-model="form.batchType">
            <el-radio-button value="IMPORT_ORDER">导入订单</el-radio-button>
            <el-radio-button value="IMPORT_USER">导入用户</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="总条数">
          <el-input-number v-model="form.total" :min="1" :max="5000" />
        </el-form-item>
        <el-form-item label="每条耗时(ms)">
          <el-input-number v-model="form.perItemMs" :min="10" :max="5000" />
        </el-form-item>
        <el-form-item label="失败率(‰)">
          <el-input-number v-model="form.failRatePermille" :min="0" :max="200" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="onSubmit">提交并开始监控</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-empty v-if="sessions.length === 0" description="暂无监控中的批次，请先提交批量任务" />

    <div v-for="session in sessions" :key="session.id" class="monitor-card">
      <el-card>
        <div class="card-header">
          <span class="batch-id">批次 #{{ session.batchId }}</span>
          <el-tag :type="stageTag(session.stage)">{{ stageText(session.stage) }}</el-tag>
          <el-tag v-if="!session.connected" type="danger" effect="plain">连接已断开，进度以快照为准</el-tag>
          <span class="spacer" />
          <el-button v-if="!session.connected" size="small" type="primary" @click="reconnect(session)">重连</el-button>
          <el-button size="small" @click="removeSession(session)">移除</el-button>
        </div>
        <el-progress :percentage="session.percent" :status="progressStatus(session)" />
        <div class="stats">
          <span>已处理 {{ session.processed }} / {{ session.total }}</span>
          <span class="ok">成功 {{ session.success }}</span>
          <span class="fail">失败 {{ session.failed }}</span>
          <span class="msg">{{ session.message }}</span>
        </div>
        <div :ref="(el) => setLogRef(session, el)" class="log-box">
          <div v-for="(line, i) in session.logs" :key="i" class="log-line" :class="line.cls">
            [{{ line.time }}] {{ line.text }}
          </div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { submitBatch, getSnapshot } from '../api/batch'
import { connectWs } from '../utils/ws'
import { useUserStore } from '../stores/user'

const route = useRoute()
const userStore = useUserStore()

const submitting = ref(false)
const form = reactive({ batchType: 'IMPORT_ORDER', total: 100, perItemMs: 100, failRatePermille: 0 })
const sessions = reactive([])
const logRefs = {}
let seq = 0

const STAGE_TEXT = { VALIDATING: '校验中', PROCESSING: '处理中', DONE: '已完成' }
const STAGE_TAG = { VALIDATING: 'info', PROCESSING: 'warning', DONE: 'success' }
const LOG_CLS = { STAGE: 'log-stage', ITEM: 'log-item', ERROR: 'log-error', DONE: 'log-done', SERVER_STOPPING: 'log-warn' }

function stageText(stage) {
  return STAGE_TEXT[stage] || stage || '-'
}

function stageTag(stage) {
  return STAGE_TAG[stage] || 'info'
}

function progressStatus(session) {
  if (session.stage === 'DONE') return session.failed > 0 ? 'warning' : 'success'
  return undefined
}

function setLogRef(session, el) {
  if (el) logRefs[session.id] = el
}

function appendLog(session, type, message) {
  session.logs.push({ time: new Date().toLocaleTimeString(), text: message || type, cls: LOG_CLS[type] || 'log-item' })
  if (session.logs.length > 200) {
    session.logs.splice(0, session.logs.length - 200)
  }
  const el = logRefs[session.id]
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

/** 用快照数据回填会话（断线补偿：重连前先拉快照，再订阅） */
function applySnapshot(session, snapshot) {
  session.stage = snapshot.stage
  session.total = snapshot.total
  session.processed = snapshot.processed
  session.success = snapshot.success
  session.failed = snapshot.failed
  session.percent = snapshot.percent
  session.message = snapshot.message
}

/** 建立 WS 连接并订阅批次进度主题 */
function startWatch(session) {
  session.connected = true
  session.ws = connectWs(
    session.batchId,
    userStore.token,
    {
      onEvent: (event) => {
        session.stage = event.stage || session.stage
        session.processed = event.processed
        session.success = event.success
        session.failed = event.failed
        session.percent = event.percent
        session.message = event.message
        appendLog(session, event.type, event.message)
      },
      onError: () => {
        session.connected = false
      }
    }
  )
}

/** 新建一个监控会话：先拉快照（断线补偿设计），再订阅 WS */
async function addSession(batchId) {
  const session = reactive({
    id: ++seq,
    batchId,
    stage: 'VALIDATING',
    total: 0,
    processed: 0,
    success: 0,
    failed: 0,
    percent: 0,
    message: '',
    logs: [],
    connected: false,
    ws: null
  })
  sessions.unshift(session)
  try {
    const snapshot = await getSnapshot(batchId)
    applySnapshot(session, snapshot)
    appendLog(session, 'STAGE', `快照：${stageText(snapshot.stage)} ${snapshot.percent}%（${snapshot.message || ''}）`)
  } catch (e) {
    appendLog(session, 'ERROR', '拉取快照失败：' + (e.message || '批次不存在或已过期'))
  }
  startWatch(session)
  return session
}

async function onSubmit() {
  submitting.value = true
  try {
    const batchId = await submitBatch({ ...form })
    ElMessage.success('批次已提交：#' + batchId)
    await addSession(batchId)
  } finally {
    submitting.value = false
  }
}

/** 重连：重新拉取快照补偿断线期间进度，再重新订阅 */
async function reconnect(session) {
  appendLog(session, 'STAGE', '正在重连：先拉取快照补偿进度，再重新订阅…')
  try {
    const snapshot = await getSnapshot(session.batchId)
    applySnapshot(session, snapshot)
    appendLog(session, 'STAGE', `快照：${stageText(snapshot.stage)} ${snapshot.percent}%（${snapshot.message || ''}）`)
  } catch (e) {
    appendLog(session, 'ERROR', '重连前拉取快照失败：' + (e.message || '批次不存在或已过期'))
  }
  startWatch(session)
}

function removeSession(session) {
  if (session.ws) session.ws.disconnect()
  const i = sessions.indexOf(session)
  if (i >= 0) sessions.splice(i, 1)
}

onMounted(() => {
  // 支持从批次历史页带 ?batchId= 直接进入监控
  const batchId = route.query.batchId
  if (batchId) {
    addSession(batchId)
  }
})

onBeforeUnmount(() => {
  sessions.forEach((s) => s.ws && s.ws.disconnect())
})
</script>

<style scoped>
.form-card { margin-bottom: 16px; }
.monitor-card { margin-bottom: 16px; }
.card-header { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; }
.batch-id { font-weight: bold; }
.spacer { flex: 1; }
.stats { display: flex; gap: 16px; margin: 8px 0 12px; font-size: 13px; color: #606266; }
.stats .ok { color: #67c23a; }
.stats .fail { color: #f56c6c; }
.stats .msg { color: #909399; flex: 1; text-align: right; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.log-box {
  height: 180px; overflow-y: auto; background: #1f2733; border-radius: 4px;
  padding: 8px 12px; font-size: 12px; font-family: Consolas, monospace;
}
.log-line { line-height: 1.8; }
.log-item { color: #bfcbd9; }
.log-error { color: #f56c6c; }
.log-stage { color: #409eff; }
.log-done { color: #67c23a; }
.log-warn { color: #e6a23c; }
</style>
