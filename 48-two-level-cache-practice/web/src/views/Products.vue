<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="热冷二级缓存：L1 Caffeine 只留热数据（TinyLFU 淘汰驱动），冷数据只驻留 Redis。详情反复点 → L1 命中；编辑 → 失效广播清理所有实例的本地缓存。" />

    <div class="toolbar">
      <el-input v-model="query.id" placeholder="商品 ID 详情" style="width: 140px" @keyup.enter="onDetail" />
      <el-button type="primary" @click="onDetail">查详情（走缓存）</el-button>
      <el-input v-model="query.name" placeholder="名称搜索（分页不走缓存）" style="width: 200px" @keyup.enter="load" />
      <el-button @click="load(1)">查询列表</el-button>
    </div>

    <div v-if="detailResult" class="detail-box">
      <b>详情结果：</b>{{ detailResult.name }}（¥{{ detailResult.price }}，热度 {{ detailResult.viewCount }}）
      <span class="muted">—— 同一 ID 多点几次，看缓存监控页 L1 命中率上升</span>
    </div>

    <el-table :data="rows" v-loading="loading" border size="small">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="name" label="名称" />
      <el-table-column prop="price" label="价格" width="110" />
      <el-table-column prop="viewCount" label="热度" width="100" />
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button size="small" @click="onEdit(row)">编辑</el-button>
          <el-button size="small" type="warning" @click="onBroadcast(row)">发失效广播</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination class="pager" background layout="total, prev, pager, next" :total="total"
                   :current-page="query.current" :page-size="query.size"
                   @current-change="(p) => load(p)" />

    <el-dialog v-model="dialogVisible" title="编辑商品" width="420px">
      <el-form label-width="80px">
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="价格"><el-input-number v-model="form.price" :min="0.01" :precision="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSave">保存（触发失效广播）</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getProduct, pageProducts, updateProduct, evictBroadcast } from '../api/product'

const query = reactive({ current: 1, size: 10, name: '', id: '' })
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const detailResult = ref(null)
const dialogVisible = ref(false)
const form = ref({})

async function load(page) {
  loading.value = true
  try {
    query.current = page
    const data = await pageProducts({ current: query.current, size: query.size, name: query.name || undefined })
    rows.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function onDetail() {
  if (!query.id) return
  detailResult.value = await getProduct(query.id)
}

function onEdit(row) {
  form.value = { ...row }
  dialogVisible.value = true
}

async function onSave() {
  await updateProduct(form.value)
  ElMessage.success('已保存：失效广播已发出，所有实例的本地缓存已清理')
  dialogVisible.value = false
  load(query.current)
}

async function onBroadcast(row) {
  const msg = await evictBroadcast(row.id)
  ElMessage.success(msg)
}

onMounted(() => load(1))
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 12px; }
.detail-box { background: #f4f4f5; padding: 8px 10px; border-radius: 4px; margin-bottom: 12px; font-size: 13px; }
.muted { color: #909399; font-size: 12px; }
.pager { margin-top: 12px; justify-content: flex-end; }
</style>
