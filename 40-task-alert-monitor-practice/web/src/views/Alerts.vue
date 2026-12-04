<template>
  <div>
    <el-row :gutter="15">
      <el-col :span="10">
        <el-card>
          <template #header>
            <span>发送测试告警</span>
          </template>
          <el-form label-width="80px">
            <el-form-item label="任务名">
              <el-input v-model="testForm.taskName" placeholder="manual-test" />
            </el-form-item>
            <el-form-item label="告警内容">
              <el-input v-model="testForm.content" type="textarea" :rows="3"
                        placeholder="这是一条约测试告警" />
            </el-form-item>
            <el-form-item label="级别">
              <el-radio-group v-model="testForm.level">
                <el-radio value="INFO">INFO</el-radio>
                <el-radio value="WARN">WARN</el-radio>
                <el-radio value="ERROR">ERROR</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="sending" @click="onSendTest">
                发送测试告警
              </el-button>
            </el-form-item>
          </el-form>

          <template v-if="testResults.length > 0">
            <el-divider />
            <div v-for="item in testResults" :key="item.channel" class="result-item">
              <el-tag :type="item.success ? 'success' : 'danger'" effect="dark" class="result-tag">
                {{ item.channel }}
              </el-tag>
              <template v-if="item.success">
                <el-tag type="success">发送成功</el-tag>
              </template>
              <template v-else>
                <el-tag type="danger">发送失败</el-tag>
                <span class="error-text">{{ item.error }}</span>
              </template>
            </div>
          </template>
        </el-card>
      </el-col>

      <el-col :span="14">
        <el-card>
          <template #header>
            <span>告警通道</span>
          </template>
          <el-table :data="channels" v-loading="channelsLoading" stripe>
            <el-table-column prop="name" label="通道" width="140" />
            <el-table-column label="状态" width="110" align="center">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'">
                  {{ row.enabled ? '已配置' : '未配置' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="说明" min-width="220" />
          </el-table>
          <el-alert type="info" :closable="false" class="channel-tip"
                    title="企业微信通道使用群机器人 webhook（application.yml 的 alert.wecom.webhook）；邮件通道使用 SMTP（spring.mail.* + alert.email.to）。未配置 webhook / SMTP 时对应通道发送会失败并记录原因。" />
          <p class="doc-tip">
            springdoc 在线文档：
            <el-link href="http://localhost:8080/swagger-ui.html" target="_blank" type="primary">
              http://localhost:8080/swagger-ui.html
            </el-link>
          </p>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="section">
      <template #header>
        <span>告警记录</span>
      </template>
      <el-table :data="records" v-loading="recordsLoading" stripe>
        <el-table-column prop="createTime" label="时间" width="170" />
        <el-table-column label="级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="levelType(row.level)">{{ row.level }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="taskName" label="任务" width="150" show-overflow-tooltip />
        <el-table-column prop="channel" label="通道" width="110" />
        <el-table-column prop="content" label="内容" min-width="220" show-overflow-tooltip />
        <el-table-column label="结果" min-width="200">
          <template #default="{ row }">
            <template v-if="row.success === 1">
              <el-tag type="success">成功</el-tag>
            </template>
            <template v-else>
              <el-tag type="danger">失败</el-tag>
              <span class="error-text">{{ row.error }}</span>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination background layout="prev, pager, next, total" :total="total"
                       :current-page="page.current" :page-size="page.size"
                       @current-change="onPageChange" />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getAlertRecords, getChannels, testAlert } from '../api/alert'

const testForm = reactive({ taskName: 'manual-test', content: '', level: 'INFO' })
const sending = ref(false)
const testResults = ref([])

const channels = ref([])
const channelsLoading = ref(false)

const records = ref([])
const recordsLoading = ref(false)
const total = ref(0)
const page = reactive({ current: 1, size: 10 })

function levelType(level) {
  if (level === 'ERROR') return 'danger'
  if (level === 'WARN') return 'warning'
  return 'info'
}

async function onSendTest() {
  sending.value = true
  try {
    testResults.value = await testAlert({ ...testForm })
    ElMessage.success('测试告警已处理，请查看各通道发送结果')
    loadRecords()
  } finally {
    sending.value = false
  }
}

async function loadChannels() {
  channelsLoading.value = true
  try {
    channels.value = await getChannels()
  } finally {
    channelsLoading.value = false
  }
}

async function loadRecords() {
  recordsLoading.value = true
  try {
    const data = await getAlertRecords({ current: page.current, size: page.size })
    records.value = data.records || []
    total.value = data.total || 0
  } finally {
    recordsLoading.value = false
  }
}

function onPageChange(current) {
  page.current = current
  loadRecords()
}

onMounted(() => {
  loadChannels()
  loadRecords()
})
</script>

<style scoped>
.result-item { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.result-tag { width: 90px; justify-content: center; }
.error-text { color: #f56c6c; font-size: 12px; margin-left: 8px; }
.channel-tip { margin-top: 15px; }
.doc-tip { color: #909399; font-size: 13px; margin: 12px 0 0; }
.section { margin-top: 15px; }
.pager { display: flex; justify-content: flex-end; margin-top: 15px; }
</style>
