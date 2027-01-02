<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="同一业务在两种日志模式下的吞吐对照。默认启动是 sync（业务线程直接写文件）；重启加 -Dspring.profiles.active=async 后是 async（业务线程只入队，写盘由后台线程承担）。" />

    <!-- 当前模式 -->
    <div class="section">
      <h4>① 当前日志模式</h4>
      <el-tag :type="mode.profile === 'async' ? 'success' : 'warning'" size="large">
        {{ mode.profile === 'async' ? 'async（异步：后台线程写盘）' : 'sync（同步：业务线程直接写）' }}
      </el-tag>
      <span class="muted">{{ mode.tip }}</span>
    </div>

    <!-- 压测 -->
    <div class="section">
      <h4>② 压测</h4>
      <div class="toolbar">
        <span class="muted">并发数</span>
        <el-input-number v-model="threads" :min="1" :max="500" style="width: 130px" />
        <span class="muted">每请求日志行数</span>
        <el-input-number v-model="logLines" :min="0" :max="100" style="width: 140px" />
        <span class="muted">业务耗时(ms)</span>
        <el-input-number v-model="workMs" :min="0" :max="5000" style="width: 140px" />
        <el-button type="primary" :loading="running" @click="onRun">开始压测</el-button>
      </div>
      <el-table v-if="result" :data="[result]" border size="small" style="margin-top: 12px">
        <el-table-column prop="label" label="模式" width="100">
          <template #default="{ row }">
            <el-tag :type="row.label === 'async' ? 'success' : 'warning'" size="small">{{ row.label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="threads" label="并发" width="80" />
        <el-table-column prop="success" label="成功" width="90" />
        <el-table-column prop="tps" label="TPS（每秒请求）" width="150" />
        <el-table-column prop="avgMs" label="平均耗时(ms)" width="120" />
        <el-table-column prop="p95Ms" label="P95(ms)" width="100" />
      </el-table>
    </div>

    <!-- 原理卡 -->
    <el-card shadow="never" class="principle">
      <template #header><b>AsyncAppender 三个队列参数</b></template>
      <ul>
        <li><b>queueSize</b>：缓冲容量，越大越扛突发但内存占用高、丢弃延迟越高</li>
        <li><b>discardingThreshold</b>：队列达到该比例时丢弃 TRACE/DEBUG/INFO，只留 WARN/ERROR——保关键日志</li>
        <li><b>neverBlock</b>：true=队列满直接丢（保业务）；false=阻塞调用线程（保日志）——生产选 true</li>
      </ul>
      <p class="hint" style="margin-top:8px">本工程的压测是应用内线程池调业务方法（不经 HTTP/Tomcat），
        只反映日志路径开销差异；生产级压测应打真实接口（JMeter/wrk）。</p>
    </el-card>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { runBenchmark, getMode } from '../api/lab'

const mode = ref({})
const threads = ref(50)
const logLines = ref(10)
const workMs = ref(5)
const running = ref(false)
const result = ref(null)

async function onRun() {
  running.value = true
  try {
    result.value = await runBenchmark({
      threads: threads.value,
      logLines: logLines.value,
      workMs: workMs.value
    })
    ElMessage.success('压测完成')
  } finally {
    running.value = false
  }
}

onMounted(async () => {
  mode.value = await getMode()
})
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.muted { color: #909399; font-size: 12px; margin-left: 12px; }
.principle ul { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
</style>
