<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="百万级推送的内存控制三件套：范围分片（无深分页）+ 有界线程池（背压）+ 逐片加载（内存 O(片大小)），对照 naive 全量加载的内存爆炸。限速器保护下游网关。" />

    <!-- 数据准备 -->
    <div class="section">
      <h4>① 生成推送目标（分批插入）</h4>
      <div class="toolbar">
        <el-radio-group v-model="genCount">
          <el-radio-button :value="10000">1 万</el-radio-button>
          <el-radio-button :value="100000">10 万</el-radio-button>
          <el-radio-button :value="500000">50 万</el-radio-button>
        </el-radio-group>
        <el-button type="primary" :loading="generating" @click="onGenerate">生成用户</el-button>
        <span v-if="genInserted" class="muted">已插入 {{ fmt(genInserted) }} 条<template v-if="genDone">（完成）</template></span>
      </div>
    </div>

    <!-- 分片推送 -->
    <div class="section">
      <h4>② 分片推送（推荐）</h4>
      <div class="toolbar">
        <el-input v-model="title" placeholder="消息标题" style="width: 180px" />
        <span class="muted">片大小</span>
        <el-input-number v-model="shardSize" :min="500" :max="20000" :step="500" style="width: 130px" />
        <span class="muted">每线程限速/秒</span>
        <el-input-number v-model="rateLimit" :min="0" :max="5000" :step="100" style="width: 130px" />
        <el-button type="success" :loading="pushing" @click="onPush">开始推送</el-button>
      </div>
      <div v-if="pushStarted" class="progress-box">
        <el-progress :percentage="snap.percent" :status="snap.percent >= 100 ? 'success' : ''" />
        <div class="stat-row">
          <el-statistic title="总目标" :value="snap.total" />
          <el-statistic title="已推送" :value="snap.pushed" />
          <el-statistic title="失败" :value="snap.failed" />
          <el-statistic title="耗时(ms)" :value="snap.costMs" />
          <el-statistic title="峰值内存(MB)" :value="snap.peakMemoryMb" />
        </div>
        <p class="hint">观察峰值内存：无论总量 10 万还是 50 万，峰值基本不变——内存只与片大小/线程池有关。
          对比下方 naive 的「加载即涨」。</p>
      </div>
    </div>

    <!-- naive 对照 -->
    <div class="section">
      <h4>③ naive 全量加载（反面教材）</h4>
      <el-button type="danger" size="small" :loading="naiveRunning" @click="onNaive">全量加载对照</el-button>
      <div v-if="naiveResult" class="naive-result">
        <p>加载用户 {{ fmt(naiveResult.loadedUsers) }} 条 → 内存增量 <b class="bad">{{ naiveResult.memoryDeltaMb.toFixed(1) }} MB</b>，耗时 {{ naiveResult.costMs }}ms</p>
        <p class="hint">{{ naiveResult.message }}——naive 的内存随总量线性增长，50 万用户对象轻松吃掉数百 MB；分片方案把它压成 O(片大小)。</p>
      </div>
    </div>
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { generateUsers, genProgress, pushSharded, getPushProgress, pushNaive } from '../api/pushlab'

const genCount = ref(100000)
const generating = ref(false)
const genInserted = ref(0)
const genDone = ref(false)
const title = ref('系统公告')
const shardSize = ref(2000)
const rateLimit = ref(500)
const pushing = ref(false)
const pushStarted = ref(false)
const snap = ref({ percent: 0, total: 0, pushed: 0, failed: 0, costMs: 0, peakMemoryMb: 0 })
const naiveRunning = ref(false)
const naiveResult = ref(null)

let genJobId = ''
let pushTimer = null

async function onGenerate() {
  generating.value = true
  genDone.value = false
  genInserted.value = 0
  try {
    genJobId = await generateUsers(genCount.value)
    while (true) {
      await new Promise(r => setTimeout(r, 1000))
      const p = await genProgress(genJobId)
      genInserted.value = p?.inserted || 0
      if (p?.finished === 1) {
        genDone.value = true
        ElMessage.success(`生成完成：${genInserted.value} 条`)
        break
      }
    }
  } finally {
    generating.value = false
  }
}

async function onPush() {
  pushing.value = true
  pushStarted.value = true
  try {
    await pushSharded(title.value, shardSize.value, rateLimit.value)
    ElMessage.success('推送已开始，进度自动刷新')
    pushTimer = setInterval(async () => {
      snap.value = await getPushProgress()
      if (!snap.value.running && snap.value.percent >= 100) {
        clearInterval(pushTimer)
        pushing.value = false
        ElMessage.success('推送完成')
      }
    }, 1000)
  } catch (e) {
    pushing.value = false
    ElMessage.error('推送失败：' + (e?.message || e))
  }
}

async function onNaive() {
  naiveRunning.value = true
  try {
    naiveResult.value = await pushNaive(title.value, 20000)
  } finally {
    naiveRunning.value = false
  }
}

onBeforeUnmount(() => pushTimer && clearInterval(pushTimer))
</script>


<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.muted { color: #909399; font-size: 12px; }
.progress-box { margin-top: 12px; }
.stat-row { display: flex; gap: 40px; margin-top: 12px; }
.hint { color: #909399; font-size: 12px; margin-top: 8px; }
.naive-result { margin-top: 10px; background: #fef0f0; padding: 10px; border-radius: 4px; font-size: 13px; }
.bad { color: #f56c6c; }
</style>
