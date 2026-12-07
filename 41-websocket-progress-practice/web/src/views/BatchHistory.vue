<template>
  <div class="batch-history">
    <el-card>
      <div class="toolbar">
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 160px" @change="onSearch">
          <el-option label="校验中" value="VALIDATING" />
          <el-option label="处理中" value="PROCESSING" />
          <el-option label="已完成" value="DONE" />
        </el-select>
        <el-button type="primary" @click="onSearch">查询</el-button>
      </div>
      <el-table :data="rows" v-loading="loading" border>
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column label="批次类型" width="120">
          <template #default="{ row }">{{ batchTypeText(row.batchType) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="160">
          <template #default="{ row }">
            <span class="ok">{{ row.success }}</span> + <span class="fail">{{ row.failed }}</span> / {{ row.total }}
          </template>
        </el-table-column>
        <el-table-column prop="username" label="提交人" width="120" />
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column prop="finishTime" label="完成时间" width="180" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goRealtime(row)">查看实时</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        class="pager"
        v-model:current-page="query.current"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="onSearch"
      />
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getBatchPage } from '../api/batch'

const router = useRouter()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, status: '' })

const STATUS_TEXT = { VALIDATING: '校验中', PROCESSING: '处理中', DONE: '已完成' }
const STATUS_TAG = { VALIDATING: 'info', PROCESSING: 'warning', DONE: 'success' }
const BATCH_TYPE_TEXT = { IMPORT_ORDER: '导入订单', IMPORT_USER: '导入用户' }

function statusText(status) {
  return STATUS_TEXT[status] || status || '-'
}

function statusTag(status) {
  return STATUS_TAG[status] || 'info'
}

function batchTypeText(type) {
  return BATCH_TYPE_TEXT[type] || type || '-'
}

async function load() {
  loading.value = true
  try {
    const data = await getBatchPage({ ...query })
    rows.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  load()
}

function goRealtime(row) {
  router.push({ path: '/realtime', query: { batchId: row.id } })
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; gap: 12px; margin-bottom: 16px; }
.ok { color: #67c23a; }
.fail { color: #f56c6c; }
.pager { margin-top: 16px; justify-content: flex-end; }
</style>
