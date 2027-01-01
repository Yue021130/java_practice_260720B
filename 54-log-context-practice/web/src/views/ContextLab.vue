<template>
  <el-card>
    <el-alert type="info" :closable="false" class="tip"
              title="每行日志自带身份标签：traceId / userId / clientIp / 请求路径 / method。操作后看后端控制台日志——登录态下 userId=admin，退出登录后是 anonymous。MDC 由 LogContextFilter 统一注入。" />

    <div class="section">
      <h4>① 产生操作（登录态）</h4>
      <div class="toolbar">
        <el-button type="primary" @click="onCreate">下单（日志带身份标签）</el-button>
        <el-button @click="onQuery">查询订单</el-button>
      </div>
    </div>

    <div class="section">
      <h4>② 日志长这样（pattern 对照）</h4>
      <pre class="log-line">2026-10-08 14:30:00.123 INFO  [http-nio-8080-exec-1] [a1b2c3d4e5f6...] [admin] [203.0.113.1] [/api/demo/order] [POST] c.e.l.OrderService - 下单：金额 99.00</pre>
      <p class="hint">退出登录后再操作，同一行日志的 [admin] 会变 [anonymous]——身份标签的差异现场。</p>
    </div>

    <div class="section">
      <h4>③ 原理与坑</h4>
      <el-card shadow="never">
        <ul class="desc-list">
          <li><b>注入时机坑：</b>LogContextFilter 必须在 Sa-Token 认证 Filter 之后注册，否则 StpUtil 拿不到登录态，userId 永远 anonymous——代码里用 @Order(LOWEST_PRECEDENCE) 保证。</li>
          <li><b>X-Forwarded-For 信任边界：</b>该头可被伪造，取第一个 IP 作展示用；安全判定要配合网关。</li>
          <li><b>检索价值：</b>每行日志带 userId——按用户拉全部操作日志、按 IP 追踪异常来源，都是直接可用的。</li>
          <li><b>MDC 清理铁律：</b>finally 全清，否则 Tomcat 线程复用串号（37 章同款）。</li>
        </ul>
      </el-card>
    </div>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createOrder, getOrder } from '../api/contextlab'

async function onCreate() {
  await createOrder(99.00)
  ElMessage.success('下单成功——看后端控制台日志，userId/IP/路径已带上')
}

async function onQuery() {
  await getOrder(1)
  ElMessage.success('查询完成——看后端控制台日志')
}

onMounted(() => { })
</script>

<style scoped>
.tip { margin-bottom: 15px; }
.section { margin-bottom: 20px; }
.section h4 { margin: 0 0 10px; }
.toolbar { display: flex; gap: 10px; }
.log-line { background: #f5f7fa; padding: 10px; border-radius: 4px; font-size: 12px; white-space: pre-wrap; word-break: break-all; margin: 0; }
.hint { color: #909399; font-size: 12px; margin: 8px 0 0; }
.desc-list { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.9; }
</style>
