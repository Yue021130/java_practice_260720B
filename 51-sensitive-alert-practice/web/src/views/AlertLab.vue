<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="日志即告警源：任何 ERROR 日志经自定义 Appender → AsyncAppender → 钉钉/企微 秒级推送；@SensitiveOp 标注的敏感操作执行成功即告警。未配置 webhook 时告警记录仍落 alert_record 表，链路可验证。" />

    <!-- 触发区 -->
    <div class="section">
      <h4>① 触发告警</h4>
      <div class="toolbar">
        <el-button type="danger" :loading="running === 'err'" @click="onError">制造异常（ERROR → 秒级推送）</el-button>
        <el-button type="warning" :loading="running === 'errs'" @click="onErrors">连发 10 条 ERROR（验证冷却限频）</el-button>
        <el-button :loading="running === 'normal'" @click="onNormal">正常操作（对照：不告警）</el-button>
        <el-button type="primary" :loading="running === 'del'" @click="onDeleteOrder">敏感操作：删除订单</el-button>
        <el-button size="small" @click="onInit">初始化订单数据</el-button>
      </div>
      <p v-if="lastNote" class="note">{{ lastNote }}</p>
    </div>

    <!-- 时效对比 -->
    <div class="section">
      <h4>② 发现时效：秒级 vs 小时级</h4>
      <el-card shadow="never" class="latency">
        <div v-if="latency && latency.elapsedMs != null" class="latency-box">
          <el-statistic title="ERROR 产生 → 推送完成（实测毫秒）" :value="latency.elapsedMs" :precision="1" />
          <p class="hint">{{ latency.note }}</p>
        </div>
        <p v-else class="hint">{{ latency?.note || '还没有告警——先点「制造异常」' }}</p>
      </el-card>
    </div>

    <!-- 订单列表（敏感操作对象） -->
    <div class="section">
      <h4>③ 订单列表（删除即敏感操作告警）</h4>
      <el-table :data="orders" border size="small">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="orderNo" label="订单号" />
        <el-table-column prop="amount" label="金额" width="120" />
        <el-table-column prop="createTime" label="创建时间" width="180" />
      </el-table>
    </div>

    <!-- 通道配置说明 -->
    <div class="section">
      <h4>④ 通道配置</h4>
      <el-card shadow="never">
        <ul class="desc-list">
          <li>企微群机器人：<code>WECOM_WEBHOOK</code>（群设置 → 智能群助手 → 添加机器人）</li>
          <li>钉钉机器人：<code>DINGTALK_WEBHOOK</code> + <code>DINGTALK_AT_MOBILES</code>（被@手机号，逗号分隔）</li>
          <li>未配置：通道 disabled，告警正常落 alert_record 表，配好 webhook 即通</li>
        </ul>
      </el-card>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { makeError, makeErrors, normalOp, deleteOrder, initOrders, orderPage, getLatency } from '../api/alertlab'

const running = ref('')
const lastNote = ref('')
const latency = ref(null)
const orders = ref([])

async function run(key, fn, noteHandler) {
  running.value = key
  try {
    const msg = await fn()
    lastNote.value = msg
    ElMessage.success('已执行')
    setTimeout(refreshLatency, 800)
  } finally {
    running.value = ''
  }
}

const onError = () => run('err', makeError)
const onErrors = () => run('errs', () => makeErrors(10))
const onNormal = () => run('normal', normalOp)

async function onDeleteOrder() {
  if (!orders.value.length) {
    ElMessage.warning('先初始化订单数据')
    return
  }
  running.value = 'del'
  try {
    const target = orders.value[0]
    lastNote.value = await deleteOrder(target.id)
    ElMessage.success('订单已删除，敏感操作告警已推送')
    await loadOrders()
    setTimeout(refreshLatency, 800)
  } finally {
    running.value = ''
  }
}

async function onInit() {
  await initOrders()
  ElMessage.success('已生成 5 条订单')
  await loadOrders()
}

async function loadOrders() {
  const data = await orderPage({ current: 1, size: 10 })
  orders.value = data.records
}

async function refreshLatency() {
  latency.value = await getLatency()
}

onMounted(() => {
  loadOrders()
  refreshLatency()
})
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.note { color: #606266; font-size: 13px; background: #f4f4f5; padding: 8px 10px; border-radius: 4px; margin: 10px 0 0; }
.latency-box { display: flex; align-items: center; gap: 30px; }
.hint { color: #909399; font-size: 12px; margin: 6px 0 0; }
.desc-list { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
.desc-list code { background: #f0f0f0; padding: 1px 5px; border-radius: 3px; }
</style>
