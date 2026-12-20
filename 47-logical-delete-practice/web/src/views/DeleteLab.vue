<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="逻辑删除三大坑：唯一索引冲突（时间戳删除法解决）/ 查询自动过滤的范围（MP 方法链加、手写 SQL 不加）/ 恢复数据的两难（先查同名冲突）。" />

    <el-tabs v-model="tab">
      <!-- 账号管理 -->
      <el-tab-pane label="账号管理" name="accounts">
        <div class="toolbar">
          <el-input v-model="newUsername" placeholder="用户名（可重复删除重建验证唯一索引）" style="width: 260px" />
          <el-input v-model="newNickname" placeholder="昵称" style="width: 150px" />
          <el-button type="primary" @click="onCreate">创建</el-button>
          <el-button size="small" @click="load">刷新</el-button>
        </div>
        <el-table :data="accounts" border size="small">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="username" label="用户名" />
          <el-table-column prop="nickname" label="昵称" />
          <el-table-column prop="deleted" label="deleted" width="150">
            <template #default="{ row }">
              <el-tag size="small" :type="row.deleted === 0 ? 'success' : 'info'">
                {{ row.deleted === 0 ? '0（活）' : row.deleted + '（时间戳）' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" width="170" />
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button size="small" type="danger" @click="onDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <h4 class="sub-title">回收站（已删账号，可恢复）</h4>
        <el-table :data="recycled" border size="small">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="username" label="用户名" />
          <el-table-column prop="deleted" label="deleted（时间戳）" width="180" />
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button size="small" type="success" @click="onRestore(row)">恢复</el-button>
            </template>
          </el-table-column>
          <template #empty>回收站为空</template>
        </el-table>
      </el-tab-pane>

      <!-- 三坑演示 -->
      <el-tab-pane label="三坑演示" name="demos">
        <div class="demo-grid">
          <el-card shadow="never" class="demo-card">
            <template #header><b>坑① 唯一索引冲突</b></template>
            <p class="desc">错误设计（uk 只有 username，deleted 存 0/1）：删后重建同名 → 唯一键冲突，这个名字被已删行永久占用。</p>
            <el-input v-model="pitfallName" placeholder="演示用户名" size="small" style="width: 180px" />
            <el-button size="small" type="danger" @click="onDemoPitfall">在错误设计的表上重演</el-button>
            <p v-if="pitfallResult" class="result bad-text">{{ pitfallResult.outcome }}</p>
          </el-card>

          <el-card shadow="never" class="demo-card">
            <template #header><b>坑② 查询自动过滤的范围</b></template>
            <p class="desc">MP 方法链自动加 deleted=0；手写 @Select SQL 不加——已删数据会混入查询结果。</p>
            <el-button size="small" type="warning" @click="onDemoFilter">运行对照实验</el-button>
            <div v-if="filterResult" class="result">
              <p>删除前手写 SQL 查出：<b>{{ filterResult.beforeDelete }}</b> 条</p>
              <p>删除后 MP 方法链查出：<b>{{ filterResult.mpMethodChainCount }}</b> 条（自动过滤 ✓）</p>
              <p>删除后手写 SQL 查出：<b class="bad-text">{{ filterResult.manualSqlCount }}</b> 条（坑！已删数据混入）</p>
            </div>
          </el-card>

          <el-card shadow="never" class="demo-card">
            <template #header><b>坑③ 恢复的两难</b></template>
            <p class="desc">恢复时若已存在同名活账号：明确拒绝，不静默覆盖。去「账号管理」删一个、重建同名、再恢复回收站里的——看冲突提示。</p>
          </el-card>
        </div>
        <el-card shadow="never" class="summary">
          <template #header><b>正确姿势（时间戳删除法）</b></template>
          <ul>
            <li>唯一索引带 deleted：<code>uk(username, deleted)</code></li>
            <li>deleted 存毫秒时间戳（非 0/1）：<code>@TableLogic(value="0", delval="UNIX_TIMESTAMP()*1000")</code>，删 N 次有 N 个值，永不冲突</li>
            <li>回收站/恢复必须手写 SQL（MP 方法链被自动过滤挡住已删数据）</li>
            <li>恢复前校验同名活账号，冲突明确拒绝 + 留审计</li>
          </ul>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listAccounts, createAccount, deleteAccount, recycleBin, restoreAccount, demoUniqueIndex, demoAutoFilter } from '../api/accountlab'

const tab = ref('accounts')
const accounts = ref([])
const recycled = ref([])
const newUsername = ref('')
const newNickname = ref('')
const pitfallName = ref('zhangsan')
const pitfallResult = ref(null)
const filterResult = ref(null)

async function load() {
  accounts.value = await listAccounts()
  recycled.value = await recycleBin()
}

async function onCreate() {
  if (!newUsername.value.trim()) return
  await createAccount(newUsername.value.trim(), newNickname.value.trim())
  ElMessage.success('创建成功——同一名字删除后可再重建（时间戳 deleted 不冲突）')
  newUsername.value = ''
  await load()
}

async function onDelete(row) {
  await deleteAccount(row.id)
  ElMessage.success(`已删除 ${row.username}（deleted=时间戳）`)
  await load()
}

async function onRestore(row) {
  try {
    await restoreAccount(row.id)
    ElMessage.success('已恢复')
  } catch (e) {
    ElMessage.error(e?.message || '恢复失败（可能同名冲突）')
  }
  await load()
}

async function onDemoPitfall() {
  pitfallResult.value = await demoUniqueIndex(pitfallName.value)
}

async function onDemoFilter() {
  filterResult.value = await demoAutoFilter()
}

onMounted(load)
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 12px; }
.sub-title { margin: 18px 0 8px; }
.demo-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; margin-bottom: 12px; }
@media (max-width: 1100px) { .demo-grid { grid-template-columns: 1fr; } }
.demo-card .desc { color: #606266; font-size: 12px; min-height: 48px; }
.demo-card .el-button { margin-top: 8px; }
.result { margin-top: 10px; font-size: 12px; background: #f4f4f5; padding: 8px; border-radius: 4px; }
.result p { margin: 2px 0; }
.bad-text { color: #f56c6c; }
.summary ul { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
.summary code { background: #f0f0f0; padding: 1px 5px; border-radius: 3px; }
</style>
