<template>
  <div>
    <el-row :gutter="15">
      <el-col :span="6">
        <el-card class="stat-card">
          <div class="stat-label">待消费数（ZSET）</div>
          <div class="stat-value">{{ stats.pending }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card">
          <div class="stat-label">已提交</div>
          <div class="stat-value">{{ stats.submitted }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card">
          <div class="stat-label">已消费</div>
          <div class="stat-value">{{ stats.completed }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card">
          <div class="stat-label">消费状态</div>
          <div class="stat-value">
            <el-tag :type="stats.running ? 'success' : 'info'">
              {{ stats.running ? '运行中' : '已暂停' }}
            </el-tag>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="section">
      <template #header>
        <span>消费开关</span>
      </template>
      <el-alert type="warning" :closable="false" class="tip"
                title="暂停消费后，创建短延迟订单不会自动取消，可用来验证 pause；点击「恢复消费」后积压的到期消息会补上消费。" />
      <el-button type="danger" :disabled="!stats.running" :loading="acting" @click="onPause">
        暂停消费
      </el-button>
      <el-button type="success" :disabled="stats.running" :loading="acting" @click="onResume">
        恢复消费
      </el-button>
    </el-card>

    <el-card class="section">
      <template #header>
        <span>优雅停机演练</span>
      </template>
      <el-steps direction="vertical" :active="4" class="steps">
        <el-step title="创建几个 30 秒延迟订单" description="在「订单管理」页连续创建多个延迟 30 秒的订单，不支付。" />
        <el-step title="在订单处理中途停止应用"
                 description="Docker 环境执行 docker stop -t 30 <容器名>；本地直接 Ctrl+C。" />
        <el-step title="观察日志"
                 description="停止接收新请求 → @Scheduled 停止触发 → 在途任务排空 → 进程退出。" />
        <el-step title="重启验证"
                 description="重启后 ZSET 里未消费的消息继续被消费，已到期订单照常自动取消。" />
      </el-steps>
      <el-divider />
      <div class="config-block">
        <p>相关配置（application.yml）：</p>
        <pre>server:
  shutdown: graceful            # 开启优雅停机
spring:
  lifecycle:
    timeout-per-shutdown-phase: 20s   # 在途任务最长等待 20 秒排空</pre>
      </div>
    </el-card>

    <el-card class="section">
      <template #header>
        <span>API 文档</span>
      </template>
      <p>springdoc-openapi 在线文档地址：
        <el-link href="http://localhost:8080/swagger-ui.html" target="_blank" type="primary">
          http://localhost:8080/swagger-ui.html
        </el-link>
      </p>
      <p class="doc-tip">生产环境可通过 <code>@Profile("dev")</code> 限定文档配置类，或设置
        <code>springdoc.swagger-ui.enabled=false</code> 关闭在线文档。</p>
    </el-card>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getQueueStats, pauseQueue, resumeQueue } from '../api/queue'

const stats = reactive({ pending: 0, submitted: 0, completed: 0, running: true })
const acting = ref(false)

let timer = null

async function loadStats() {
  const data = await getQueueStats()
  Object.assign(stats, data)
}

async function onPause() {
  acting.value = true
  try {
    await pauseQueue()
    ElMessage.success('已暂停消费')
    await loadStats()
  } finally {
    acting.value = false
  }
}

async function onResume() {
  acting.value = true
  try {
    await resumeQueue()
    ElMessage.success('已恢复消费')
    await loadStats()
  } finally {
    acting.value = false
  }
}

onMounted(() => {
  loadStats()
  timer = setInterval(loadStats, 2000)
})

onBeforeUnmount(() => {
  clearInterval(timer)
})
</script>

<style scoped>
.stat-card { text-align: center; }
.stat-label { color: #909399; font-size: 13px; margin-bottom: 8px; }
.stat-value { font-size: 24px; font-weight: bold; }
.section { margin-top: 15px; }
.tip { margin-bottom: 15px; }
.steps { padding-left: 10px; }
.config-block p { margin: 0 0 8px; color: #606266; }
.config-block pre {
  background: #f5f7fa; padding: 12px; border-radius: 4px;
  font-size: 13px; line-height: 1.6;
}
.doc-tip { color: #909399; font-size: 13px; }
.doc-tip code {
  background: #f5f7fa; padding: 1px 5px; border-radius: 3px; font-size: 12px;
}
</style>
