<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="启动加 -Dspring.profiles.active=structured 后日志变 JSON（写 logs/app.json），本页模拟 ELK 按字段检索——级别/traceId/关键词都是字段过滤，不是 grep。" />

    <!-- 产生日志 -->
    <div class="section">
      <h4>① 产生演示日志</h4>
      <div class="toolbar">
        <el-button size="small" @click="onDemo('plain')">普通业务日志</el-button>
        <el-button size="small" type="primary" @click="onDemo('mdc')">带链路日志（MDC）</el-button>
        <el-button size="small" type="success" @click="onDemo('fields')">带业务字段日志</el-button>
        <el-button size="small" type="danger" @click="onDemo('exception')">异常日志</el-button>
        <span v-if="lastTraceId" class="muted">本次 traceId：{{ lastTraceId }}（复制去检索）</span>
      </div>
    </div>

    <!-- 检索 -->
    <div class="section">
      <h4>② 模拟 Kibana 检索（与逻辑）</h4>
      <div class="toolbar">
        <el-select v-model="query.level" placeholder="级别" clearable style="width: 110px">
          <el-option label="INFO" value="INFO" />
          <el-option label="WARN" value="WARN" />
          <el-option label="ERROR" value="ERROR" />
        </el-select>
        <el-input v-model="query.traceId" placeholder="traceId" clearable style="width: 200px" />
        <el-input v-model="query.keyword" placeholder="关键词（任意字段包含）" clearable style="width: 200px" @keyup.enter="onQuery" />
        <el-button type="primary" @click="onQuery">检索</el-button>
      </div>
      <el-table :data="entries" border size="small">
        <el-table-column prop="timestamp" label="时间" width="200" />
        <el-table-column label="级别" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.level === 'ERROR' ? 'danger' : 'info'">{{ row.level }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="logger" label="logger" width="220" show-overflow-tooltip />
        <el-table-column prop="message" label="消息" show-overflow-tooltip />
        <el-table-column prop="traceId" label="traceId" width="170" show-overflow-tooltip />
        <el-table-column type="expand" label="原始 JSON">
          <template #default="{ row }">
            <pre class="json-view">{{ pretty(row.rawJson) }}</pre>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 对照 -->
    <div class="section">
      <h4>③ 同一条日志：文本 vs JSON</h4>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-card shadow="never">
            <template #header><b>文本（grep 时代）</b></template>
            <pre class="compare">{{ compare.text }}</pre>
            <p class="hint">字段挤在 message 里：想按 amount 聚合？先写正则，还怕字段值里有空格。</p>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card shadow="never">
            <template #header><b>JSON（ELK 时代）</b></template>
            <pre class="compare">{{ pretty(compare.json) }}</pre>
            <p class="hint">每个字段独立：Kibana 里 <code>level:ERROR AND amount &gt; 500</code> 直接查。</p>
          </el-card>
        </el-col>
      </el-row>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { demoPlain, demoMdc, demoFields, demoException, queryLogs, getCompare } from '../api/loglab'

const query = reactive({ level: '', traceId: '', keyword: '' })
const entries = ref([])
const lastTraceId = ref('')
const compare = ref({ text: '', json: '' })

function pretty(json) {
  try {
    return JSON.stringify(JSON.parse(json), null, 2)
  } catch {
    return json
  }
}

async function onDemo(type) {
  const fn = { plain: demoPlain, mdc: demoMdc, fields: demoFields, exception: demoException }[type]
  const result = await fn()
  if (type === 'mdc' && result && result.length < 40) {
    lastTraceId.value = result
    ElMessage.success('产生成功，traceId 已记录——去检索')
  } else {
    ElMessage.success(result || '产生成功')
  }
  setTimeout(onQuery, 500)
}

async function onQuery() {
  entries.value = await queryLogs({
    level: query.level || undefined,
    traceId: query.traceId || undefined,
    keyword: query.keyword || undefined
  })
}

onMounted(async () => {
  compare.value = await getCompare()
  onQuery()
})
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.muted { color: #909399; font-size: 12px; }
.json-view { background: #f5f7fa; padding: 10px; border-radius: 4px; font-size: 12px; margin: 0; }
.compare { background: #f5f7fa; padding: 10px; border-radius: 4px; font-size: 12px; white-space: pre-wrap; word-break: break-all; margin: 0; }
.hint { color: #909399; font-size: 12px; margin: 8px 0 0; }
.hint code { background: #f0f0f0; padding: 1px 5px; border-radius: 3px; }
</style>
