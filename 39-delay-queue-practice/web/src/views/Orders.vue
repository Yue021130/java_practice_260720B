<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="创建订单后若不支付，到期自动取消；演示时把延迟选 30 秒，观察状态从「待支付」自动变「已取消」。" />

    <div class="toolbar">
      <el-input v-model="query.orderNo" placeholder="订单号" clearable style="width: 200px"
                @keyup.enter="load(1)" />
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
        <el-option label="待支付" value="PENDING_PAY" />
        <el-option label="已支付" value="PAID" />
        <el-option label="已取消" value="CANCELLED" />
      </el-select>
      <el-button type="primary" @click="load(1)">查询</el-button>
      <el-button @click="onReset">重置</el-button>
      <el-button @click="load(query.current)">刷新</el-button>
      <el-button type="success" @click="onAdd">创建订单</el-button>
    </div>

    <el-table :data="tableData" v-loading="loading" border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="orderNo" label="订单号" width="200" show-overflow-tooltip />
      <el-table-column prop="amount" label="金额" width="100" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="username" label="下单用户" width="110" />
      <el-table-column prop="expireAt" label="过期时间" width="170" />
      <el-table-column prop="payTime" label="支付时间" width="170" />
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 'PENDING_PAY'" size="small" type="success"
                     @click="onPay(row)">模拟支付</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination class="pager" background layout="total, prev, pager, next" :total="total"
                   :current-page="query.current" :page-size="query.size"
                   @current-change="(p) => load(p)" />

    <el-dialog v-model="dialogVisible" title="创建订单" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="订单号" prop="orderNo">
          <el-input v-model="form.orderNo" />
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="form.amount" :min="0.01" :precision="2" />
        </el-form-item>
        <el-form-item label="延迟时间">
          <el-radio-group v-model="form.delaySeconds">
            <el-radio :value="30">30 秒</el-radio>
            <el-radio :value="60">1 分钟</el-radio>
            <el-radio :value="1800">30 分钟</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSave">创建</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageOrders, saveOrder, payOrder } from '../api/order'

const loading = ref(false)
const saving = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, orderNo: '', status: '' })

const dialogVisible = ref(false)
const formRef = ref()
const emptyForm = { orderNo: '', amount: 9.99, delaySeconds: 30 }
const form = reactive({ ...emptyForm })

const rules = {
  orderNo: [{ required: true, message: '请输入订单号', trigger: 'blur' }]
}

const STATUS_MAP = {
  PENDING_PAY: { text: '待支付', type: 'warning' },
  PAID: { text: '已支付', type: 'success' },
  CANCELLED: { text: '已取消', type: 'info' }
}
function statusText(status) {
  return STATUS_MAP[status]?.text || status
}
function statusType(status) {
  return STATUS_MAP[status]?.type || 'info'
}

let timer = null

async function load(page) {
  loading.value = true
  try {
    query.current = page
    const data = await pageOrders(query)
    tableData.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function onReset() {
  query.orderNo = ''
  query.status = ''
  load(1)
}

function onAdd() {
  Object.assign(form, emptyForm, { orderNo: 'ORDER' + Date.now() })
  dialogVisible.value = true
}

async function onSave() {
  await formRef.value.validate()
  saving.value = true
  try {
    await saveOrder(form)
    ElMessage.success('订单已创建并进入延迟队列')
    dialogVisible.value = false
    load(1)
  } finally {
    saving.value = false
  }
}

async function onPay(row) {
  await ElMessageBox.confirm(`确定支付订单 [${row.orderNo}] 吗？`, '提示', { type: 'warning' })
  await payOrder(row.id)
  ElMessage.success('支付成功')
  load(query.current)
}

// 页面有数据时每 3 秒轮询，观察订单到期自动取消
function startPolling() {
  timer = setInterval(() => {
    if (tableData.value.length > 0) {
      load(query.current)
    }
  }, 3000)
}

onMounted(() => {
  load(1)
  startPolling()
})

onBeforeUnmount(() => {
  clearInterval(timer)
})
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 15px; }
.pager { margin-top: 15px; justify-content: flex-end; }
</style>
