<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="下单编排：三任务并行（券/积分/通知）。券与积分是关键任务——失败触发 Saga 逆序补偿；通知非关键——失败只告警不回滚。通知可注入延迟演示超时。" />

    <!-- 下单表单 -->
    <div class="section">
      <h4>① 下单触发编排</h4>
      <div class="toolbar">
        <span class="muted">金额</span>
        <el-input-number v-model="amount" :min="0.01" :precision="2" style="width: 140px" />
        <el-checkbox v-model="failCoupon">发券失败</el-checkbox>
        <el-checkbox v-model="failPoints">积分失败</el-checkbox>
        <el-checkbox v-model="slowNotify">通知延迟 2s（超时演示）</el-checkbox>
        <el-button type="primary" :loading="running" @click="onCreate">下单</el-button>
      </div>
    </div>

    <!-- 编排结果 -->
    <div class="section" v-if="result">
      <h4>② 编排结果</h4>
      <el-card shadow="never" :class="result.verdict === 'CONFIRMED' ? 'ok-card' : 'fail-card'">
        <div class="verdict">
          <el-tag :type="result.verdict === 'CONFIRMED' ? 'success' : 'danger'" size="large">
            {{ result.verdict === 'CONFIRMED' ? '订单已确认' : '订单已回滚' }}
          </el-tag>
          <span v-if="result.compensationLog?.length" class="muted">
            补偿记录：{{ result.compensationLog.join('；') }}
          </span>
        </div>
        <div class="tasks">
          <div v-for="r in result.results" :key="r.name" class="task">
            <div class="task-head">
              <b>{{ r.name }}</b>
              <el-tag size="small" :type="r.status === 'SUCCESS' ? 'success' : r.status === 'TIMEOUT' ? 'warning' : 'danger'">
                {{ r.status }}
              </el-tag>
            </div>
            <p class="muted">耗时 {{ r.costMs }}ms<template v-if="r.error"> · {{ r.error }}</template></p>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 订单列表 -->
    <div class="section">
      <h4>③ 订单列表（状态观察）</h4>
      <el-table :data="orders" border size="small">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="orderNo" label="订单号" />
        <el-table-column prop="amount" label="金额" width="110" />
        <el-table-column label="状态" width="180">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'CONFIRMED' ? 'success' : row.status === 'FAILED_ROLLED_BACK' ? 'danger' : 'info'">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
      </el-table>
    </div>

    <!-- 原理卡 -->
    <el-card shadow="never" class="principle">
      <template #header><b>四个编排关键词</b></template>
      <ul>
        <li><b>并行：</b>CompletableFuture.allOf，三任务同开</li>
        <li><b>关键性分级：</b>券/积分 critical（失败回滚），通知 nonCritical（失败告警不回滚）——「发通知失败不撤单」是生产标准</li>
        <li><b>超时：</b>orTimeout(500ms)——超时不取消任务（任务可能还在跑），只让等待方提前失败；真实取消需任务体响应中断</li>
        <li><b>Saga 补偿：</b>失败时按已成功的关键任务逆序补偿（后发成功的先撤）；补偿动作必须幂等可重放</li>
      </ul>
    </el-card>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { placeOrder, orderPage } from '../api/orch'

const amount = ref(99.00)
const failCoupon = ref(false)
const failPoints = ref(false)
const slowNotify = ref(false)
const running = ref(false)
const result = ref(null)
const orders = ref([])

async function onCreate() {
  running.value = true
  try {
    result.value = await placeOrder({
      amount: amount.value,
      failCoupon: failCoupon.value,
      failPoints: failPoints.value,
      slowNotifyMs: slowNotify.value ? 2000 : 0
    })
    ElMessage.success('编排完成，订单与记录已落库')
    await loadOrders()
  } finally {
    running.value = false
  }
}

async function loadOrders() {
  const data = await orderPage({ current: 1, size: 10 })
  orders.value = data.records
}

onMounted(loadOrders)
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.muted { color: #909399; font-size: 12px; }
.verdict { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
.tasks { display: flex; gap: 10px; flex-wrap: wrap; }
.task { flex: 1; min-width: 180px; border: 1px solid #e4e7ed; border-radius: 6px; padding: 10px; }
.task-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 4px; }
.ok-card { border-left: 4px solid #67c23a; }
.fail-card { border-left: 4px solid #f56c6c; }
.principle ul { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
</style>
