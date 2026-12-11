<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="同一事务里创建订单并发布事件，6 种「监听器类型 × 异常」组合的行为矩阵。逐个点按，观察：订单是否落库？消费记录是否落库？异常归谁？" />

    <div class="matrix">
      <div v-for="cell in cells" :key="cell.mode" class="cell" :class="cell.pitfall ? 'cell-danger' : ''">
        <div class="cell-head">
          <el-tag :type="cell.tagType" size="small">{{ cell.tag }}</el-tag>
          <b>{{ cell.name }}</b>
        </div>
        <p class="cell-desc">{{ cell.desc }}</p>
        <el-button size="small" :type="cell.pitfall ? 'danger' : 'primary'"
                   :loading="running === cell.mode" @click="onTrigger(cell)">
          触发实验
        </el-button>

        <div v-if="results[cell.mode]" class="cell-result">
          <div class="result-row">
            <span>HTTP：</span>
            <el-tag size="small" :type="results[cell.mode].httpResult.startsWith('OK') ? 'success' : 'danger'">
              {{ results[cell.mode].httpResult }}
            </el-tag>
          </div>
          <div class="result-row">
            <span>订单落库：</span>
            <el-tag size="small" :type="results[cell.mode].outcome.orderPersisted ? 'success' : 'danger'">
              {{ results[cell.mode].outcome.orderPersisted ? '已落库' : '被回滚' }}
            </el-tag>
          </div>
          <div class="result-row">
            <span>消费记录：</span>
            <el-tag size="small" :type="results[cell.mode].outcome.recordCount > 0 ? 'success' : 'info'">
              {{ results[cell.mode].outcome.recordCount }} 条
              <template v-if="results[cell.mode].outcome.asyncMode">（异步，可能有延迟）</template>
            </el-tag>
          </div>
          <p class="cell-note">{{ results[cell.mode].note }}</p>
        </div>
      </div>
    </div>

    <el-card class="summary" shadow="never">
      <template #header><b>矩阵结论</b></template>
      <ul>
        <li><b>TX_SYNC_THROW / BEFORE_COMMIT_THROW（两个坑）：</b>同步监听器在事务里抛异常 → 主事务回滚，
          订单消失，连监听器自己插入的记录也一起消失——「查不到记录」就是坑发生的证据。</li>
        <li><b>SYNC_THROW（无事务）：</b>异常传播给发布方（HTTP 500），但无事务可回滚，订单与记录都已自动提交。</li>
        <li><b>AFTER_COMMIT：</b>提交后执行，异常影响不到已提交的主事务（34 章方案）。</li>
        <li><b>ASYNC：</b>调用方立即返回；异常被 AsyncUncaughtExceptionHandler 吞掉（看后端日志 evt-async- 线程的 ERROR）——配了它至少留痕，不配无声消失。</li>
      </ul>
    </el-card>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { triggerMode } from '../api/lab'

const cells = [
  { mode: 'SYNC_THROW', name: '同步 + 无事务', tag: '对照组', tagType: 'info',
    desc: '异常直接传播给发布方；无事务可回滚' },
  { mode: 'TX_SYNC_THROW', name: '同步 + 事务', tag: '主角坑', tagType: 'danger', pitfall: true,
    desc: '监听器在发布方事务内抛异常 → 主事务回滚' },
  { mode: 'BEFORE_COMMIT_THROW', name: 'BEFORE_COMMIT', tag: '第二坑', tagType: 'danger', pitfall: true,
    desc: '提交前校验失败 → 主事务回滚' },
  { mode: 'AFTER_COMMIT', name: 'AFTER_COMMIT', tag: '安全方案', tagType: 'success',
    desc: '提交后执行，异常影响不到主事务' },
  { mode: 'ASYNC', name: '@Async 异步', tag: '异常被吞', tagType: 'warning',
    desc: '立即返回；异常进 AsyncUncaughtExceptionHandler' },
  { mode: 'ASYNC_AFTER_COMMIT', name: '提交后 + 异步', tag: '生产推荐', tagType: 'success',
    desc: '事务安全 + 非阻塞，双保险' }
]

const running = ref('')
const results = reactive({})

async function onTrigger(cell) {
  running.value = cell.mode
  try {
    results[cell.mode] = await triggerMode(cell.mode)
  } catch (e) {
    ElMessage.error('实验失败：' + (e?.message || e))
  } finally {
    running.value = ''
  }
}
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.matrix { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; margin-bottom: 15px; }
@media (max-width: 1000px) { .matrix { grid-template-columns: 1fr; } }
.cell { border: 1px solid #e4e7ed; border-radius: 6px; padding: 12px; }
.cell-danger { border-color: #f56c6c; }
.cell-head { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.cell-desc { color: #606266; font-size: 12px; min-height: 32px; margin: 0 0 10px; }
.cell-result { margin-top: 10px; border-top: 1px dashed #e4e7ed; padding-top: 8px; }
.result-row { display: flex; align-items: center; gap: 6px; font-size: 12px; margin-bottom: 4px; }
.cell-note { color: #909399; font-size: 11px; margin: 6px 0 0; }
.summary ul { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.8; }
</style>
