<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="分片上传协议：init（秒传判定+续传状态）→ chunk（分片幂等，3 并发）→ complete（合并+整文件 hash 校验+原子落库）。「暂停/继续」就是断线续传的演示。" />

    <!-- 文件选择与 hash -->
    <div class="section">
      <h4>① 选文件 → 算指纹（SHA-256 增量分块计算，大文件不卡 UI）</h4>
      <div class="toolbar">
        <input ref="fileInput" type="file" @change="onFileChange" />
        <el-button size="small" :loading="hashing" @click="onHash">计算文件指纹</el-button>
      </div>
      <div v-if="hashing || hash" class="hash-box">
        <el-progress v-if="hashing" :percentage="hashProgress" />
        <p v-if="hash">指纹：<code>{{ hash }}</code><span class="muted">（大小 {{ fmtSize(fileSize) }}，分 {{ totalChunks }} 片，每片 10MB）</span></p>
      </div>
    </div>

    <!-- 上传 -->
    <div class="section" v-if="hash">
      <h4>② 上传（断点续传/秒传自动处理）</h4>
      <div class="toolbar">
        <el-button type="primary" :loading="uploading" :disabled="uploading" @click="onUpload">开始上传</el-button>
        <el-button size="small" @click="onPause" v-if="uploading">暂停</el-button>
        <el-button size="small" @click="onResume" v-if="paused">继续（断点续传演示）</el-button>
      </div>
      <div v-if="uploading || paused || done" class="upload-box">
        <el-progress :percentage="uploadPercent" :status="done ? 'success' : (paused ? 'warning' : '')" />
        <p class="muted">已传 {{ uploadedCount }} / {{ totalChunks }} 片
          <template v-if="instantDone">（秒传：同指纹文件已存在）</template>
        </p>
      </div>
    </div>

    <!-- 已完成文件 -->
    <div class="section">
      <h4>③ 已完成文件</h4>
      <el-button size="small" @click="loadFiles">刷新</el-button>
      <el-table :data="files" border size="small" style="margin-top: 8px">
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="fileName" label="文件名" />
        <el-table-column label="大小" width="120">
          <template #default="{ row }">{{ fmtSize(row.size) }}</template>
        </el-table-column>
        <el-table-column label="指纹" show-overflow-tooltip>
          <template #default="{ row }">{{ row.fileHash.substring(0, 16) }}…</template>
        </el-table-column>
        <el-table-column prop="createTime" label="时间" width="170" />
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button size="small" @click="onDownload(row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createSha256 } from '../utils/sha256'
import { initUpload, completeUpload, listFiles, uploadChunk } from '../api/upload'

const fileInput = ref(null)
const file = ref(null)
const fileSize = ref(0)
const hashing = ref(false)
const hashProgress = ref(0)
const hash = ref('')
const totalChunks = ref(0)
const chunkSize = 10 * 1024 * 1024 // 10MB
const uploading = ref(false)
const paused = ref(false)
const done = ref(false)
const instantDone = ref(false)
const uploadedCount = ref(0)
const uploadPercent = ref(0)
const files = ref([])
let uploadId = ''
let uploadedSet = new Set()
let pauseFlag = false

function fmtSize(bytes) {
  if (bytes == null) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  if (bytes < 1024 * 1024 * 1024) return (bytes / 1024 / 1024).toFixed(1) + ' MB'
  return (bytes / 1024 / 1024 / 1024).toFixed(2) + ' GB'
}

function onFileChange(e) {
  file.value = e.target.files[0]
  fileSize.value = file.value?.size || 0
  hash.value = ''
  totalChunks.value = Math.ceil(fileSize.value / chunkSize)
  done.value = false
  instantDone.value = false
  uploadedCount.value = 0
  uploadPercent.value = 0
}

async function onHash() {
  if (!file.value) return
  hashing.value = true
  hashProgress.value = 0
  const sha = createSha256()
  const total = Math.ceil(file.value.size / chunkSize) || 1
  for (let i = 0; i < total; i++) {
    const start = i * chunkSize
    const end = Math.min(start + chunkSize, file.value.size)
    const blob = file.value.slice(start, end)
    const buf = await blob.arrayBuffer()
    sha.update(buf)
    hashProgress.value = Math.round(((i + 1) / total) * 100)
  }
  hash.value = sha.hex()
  hashing.value = false
  ElMessage.success('指纹计算完成')
}

async function onUpload() {
  uploading.value = true
  paused.value = false
  pauseFlag = false
  try {
    const init = await initUpload({
      fileName: file.value.name,
      size: file.value.size,
      fileHash: hash.value,
      chunkSize
    })
    if (init.instant) {
      instantDone.value = true
      done.value = true
      uploadPercent.value = 100
      ElMessage.success('秒传成功：同指纹文件已存在，无需上传')
      await loadFiles()
      uploading.value = false
      return
    }
    uploadId = init.uploadId
    totalChunks.value = init.totalChunks
    uploadedSet = new Set(init.uploadedChunkIndexes || [])
    uploadedCount.value = uploadedSet.size
    uploadPercent.value = Math.round((uploadedCount.value / totalChunks.value) * 100)
    await uploadAll()
  } finally {
    uploading.value = false
  }
}

function onPause() {
  pauseFlag = true
  uploading.value = false
  paused.value = true
}

async function onResume() {
  paused.value = false
  uploading.value = true
  // 重新 init 拿服务端确认的已传索引——断点续传就是「状态从服务端恢复」
  const init = await initUpload({
    fileName: file.value.name, size: file.value.size, fileHash: hash.value, chunkSize
  })
  uploadId = init.uploadId
  uploadedSet = new Set(init.uploadedChunkIndexes || [])
  await uploadAll()
}

async function uploadAll() {
  const indexes = []
  for (let i = 0; i < totalChunks.value; i++) {
    if (!uploadedSet.has(i)) indexes.push(i)
  }
  const queue = [...indexes]
  const concurrency = 3
  let cursor = 0
  async function worker() {
    while (cursor < queue.length && !pauseFlag) {
      const idx = queue[cursor++]
      const start = idx * chunkSize
      const end = Math.min(start + chunkSize, file.value.size)
      await uploadChunk(uploadId, idx, file.value.slice(start, end))
      uploadedSet.add(idx)
      uploadedCount.value = uploadedSet.size
      uploadPercent.value = Math.round((uploadedCount.value / totalChunks.value) * 100)
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, queue.length) }, () => worker()))
  if (pauseFlag) return // 暂停：不清状态，等继续
  done.value = true
  const fileId = await completeUpload(uploadId)
  ElMessage.success('上传完成，fileId=' + fileId)
  await loadFiles()
}

async function loadFiles() {
  files.value = await listFiles()
}

function onDownload(row) {
  const token = localStorage.getItem('token')
  window.open(`/api/upload/files/${row.id}/download?token=${token}`, '_blank')
}

onMounted(loadFiles)
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hash-box { margin-top: 10px; }
.upload-box { margin-top: 10px; }
.muted { color: #909399; font-size: 12px; }
code { background: #f0f0f0; padding: 1px 5px; border-radius: 3px; }
</style>
