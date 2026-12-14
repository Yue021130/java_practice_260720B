<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="并发扣库存的三种修法对照：无锁（丢失更新反面教材）/ 乐观锁 @Version + 重试（推荐）/ 悲观锁 FOR UPDATE（串行正确但吞吐低）。重点看并发实验里无锁行的「成功数对不上」。" />

    <!-- 库存状态 -->
    <div class="section">
      <h4>① 当前库存（2 秒轮询）</h4>
      <div class="stock-bar" v-if="stock">
        <el-statistic title="库存件数" :value="stock.stock" />
        <el-statistic title="版本号 version" :value="stock.version" />
        <span class="muted">每次乐观锁成功更新 version +1——它就是 ABA 的免疫来源</span>
      </div>
    </div>

    <!-- 单扣三方式 -->
    <div class="section">
      <h4>② 单扣 1 件（三种方式）</h4>
      <div class="toolbar">
        <el-button type="danger" :loading="running === 'none'" @click="onDeduct('none')">无锁扣减</el-button>
        <el-button type="success" :loading="running === 'optimistic'" @click="onDeduct('optimistic')">乐观锁扣减</el-button>
        <el-button type="warning" :loading="running === 'pessimistic'" @click="onDeduct('pessimistic')">悲观锁扣减</el-button>
        <el-tag v-if="lastDeduct" :type="lastDeduct.ok ? 'success' : 'info'" size="small">{{ lastDeduct.text }}</el-tag>
      </div>
    </div>

    <!-- 并发实证 -->
    <div class="section">
      <h4>③ 并发实证：N 个线程同时各扣 1 件</h4>
      <div class="toolbar">
        <el-radio-group v-model="threads">
          <el-radio-button :value="50">50 线程</el-radio-button>
          <el-radio-button :value="100">100 线程</el-radio-button>
          <el-radio-button :value="200">200 线程</el-radio-button>
        </el-radio-group>
        <el-button v-for="m in modes" :key="m.key" size="small" :type="m.btnType"
                   :loading="running === 'cc-' + m.key" @click="onConcurrent(m.key)">
          跑 {{ m.name }}
        </el-button>
      </div>
      <el-table :data="concurrentRows" border size="small" class="cc-table">
        <el-table-column prop="mode" label="方式" width="130" />
        <el-table-column prop="threads" label="线程数" width="90" />
        <el-table-column prop="success" label="成功数" width="90" />
        <el-table-column prop="failed" label="失败数" width="90" />
        <el-table-column prop="finalStock" label="最终库存" width="100">
          <template #default="{ row }">
            <span :class="{ 'bad': row.mode === 'NONE' && row.finalStock !== row.expected }">
              {{ row.finalStock }}<template v-if="row.mode === 'NONE'">（应剩 {{ row.expected }}）</template>
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="costMs" label="耗时(ms)" width="110" />
        <el-table-column label="解读">
          <template #default="{ row }">{{ row.note }}</template>
        </el-table-column>
      </el-table>
      <p class="hint">把库存重置为 1000 再跑：NONE 模式 100 线程后库存往往还剩 900+——
        只扣掉了个位数，其余扣减全丢了（读-改-写不原子）；OPTIMISTIC 成功数≈100、版本号+100；
        PESSIMISTIC 正确但耗时显著更长（锁串行化）。</p>
    </div>

    <!-- ABA -->
    <div class="section">
      <h4>④ ABA 问题：版本号为何天然免疫</h4>
      <el-button size="small" @click="onAba" :loading="running === 'aba'">运行 ABA 演示</el-button>
      <p v-if="abaResult" class="aba-result">{{ abaResult }}</p>
      <p class="hint">ABA：线程1读到值 A；线程2 改成 B 又改回 A；线程1 提交时「值还是 A」于是以为没被动过——
        纯值的 CAS 检不出。版本号每次都 +1，A→B→A 后 version 已从 1 变 3，中间一切变化全部可见。</p>
    </div>
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getStock, deductNone, deductOptimistic, deductPessimistic, concurrentDeduct, abaDemo } from '../api/locklab'

const STOCK_ID = 1
const stock = ref(null)
const running = ref('')
const lastDeduct = ref(null)
const threads = ref(50)
const concurrentRows = ref([])
const abaResult = ref('')

const modes = [
  { key: 'NONE', name: '无锁', btnType: 'danger' },
  { key: 'OPTIMISTIC', name: '乐观锁', btnType: 'success' },
  { key: 'PESSIMISTIC', name: '悲观锁', btnType: 'warning' }
]

const modeNotes = {
  NONE: '成功数远小于线程数 = 丢失更新：多个事务读到同一库存，各自扣 1 互相覆盖',
  OPTIMISTIC: '冲突重试后大多成功；并发越高失败越多——成功率换不加锁',
  PESSIMISTIC: '行锁串行化：全部成功但耗时随并发上升（锁等待）'
}

async function loadStock() {
  try {
    stock.value = await getStock(STOCK_ID)
  } catch (e) { /* 忽略轮询失败 */ }
}

async function onDeduct(type) {
  running.value = type
  try {
    if (type === 'none') {
      const msg = await deductNone(STOCK_ID)
      lastDeduct.value = { ok: true, text: msg }
    } else if (type === 'optimistic') {
      const r = await deductOptimistic(STOCK_ID)
      lastDeduct.value = { ok: r.success, text: r.success ? `成功（第 ${r.attempts} 次尝试）` : r.message }
    } else {
      const msg = await deductPessimistic(STOCK_ID)
      lastDeduct.value = { ok: true, text: msg }
    }
    await loadStock()
  } finally {
    running.value = ''
  }
}

async function onConcurrent(mode) {
  running.value = 'cc-' + mode
  try {
    const r = await concurrentDeduct(mode, threads.value, STOCK_ID)
    concurrentRows.value = concurrentRows.value.filter(x => x.mode !== mode)
    concurrentRows.value.push({
      mode: r.mode,
      threads: r.threads,
      success: r.success,
      failed: r.failed,
      finalStock: r.finalStock,
      expected: stock.value ? stock.value.stock - r.success + r.failed * 0 : '-',
      costMs: r.costMs,
      note: modeNotes[r.mode] || ''
    })
    await loadStock()
  } catch (e) {
    ElMessage.error('实验失败：' + (e?.message || e))
  } finally {
    running.value = ''
  }
}

async function onAba() {
  running.value = 'aba'
  try {
    abaResult.value = await abaDemo(STOCK_ID)
    await loadStock()
  } finally {
    running.value = ''
  }
}

let timer
onMounted(() => {
  loadStock()
  timer = setInterval(loadStock, 2000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.stock-bar { display: flex; align-items: center; gap: 40px; }
.muted { color: #909399; font-size: 12px; }
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.cc-table { margin-top: 12px; }
.hint { color: #909399; font-size: 12px; margin-top: 8px; }
.bad { color: #f56c6c; font-weight: bold; }
.aba-result { background: #f4f4f5; padding: 10px; border-radius: 4px; font-size: 13px; margin-top: 8px; }
</style>
