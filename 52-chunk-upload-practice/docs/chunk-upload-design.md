# 分片上传设计文档（第52章配套）

> 依据 `docs/第02篇：大文件分片上传 ＋ 断点续传——前后端完整实战.html` 落地。

## 一、协议时序

```
客户端                服务端
  │  init(name,size,hash,chunkSize)
  │ ──────────────────────────▶  ① 秒传判定（hash+size 双查 file_record）
  │                              ② 命中 → instant:true + fileId（零字节）
  │ ◀─────────── 或 ────────────  ③ 复用/新建 upload_session → 已传分片索引
  │
  │  chunk × N（3 并发，索引 0..total-1）
  │ ──────────────────────────▶  tmp/{uploadId}/{idx}.part（已存在跳过）
  │
  │  complete(uploadId)
  │ ──────────────────────────▶  ① 分片齐全校验（缺失列清单）
  │                              ② FileChannel 按序合并 → merged.tmp
  │                              ③ 整文件 SHA-256 与 init 提交值比对
  │                              ④ 通过 → ATOMIC_MOVE 到 files/ → 落库 → 清 tmp
  │ ◀──────────────────────────  fileId

断线恢复：重新 init（同用户同 hash）→ 拿到已传索引 → 只补缺失分片
```

## 二、磁盘布局与原子性

```
uploads/
├── tmp/{uploadId}/          # 进行中：complete 后整个删除
│   ├── 0.part / 1.part ...  # 分片（幂等：存在跳过）
│   └── merged.tmp           # 合并中间态（校验不过即删）
└── files/{hash}.{ext}       # 正式：hash 命名天然秒传去重
```

中断点语义：
- 上传中断：tmp/{uploadId} 保留，init 复用会话续传。
- 合并中断：merged.tmp 半成品留在 tmp，重跑 complete 覆盖重写，正式目录零污染。
- 完成后：tmp 目录整体删除，只有 files/ 留档。

## 三、hash 选型

| 算法 | 碰撞 | 速度 | 结论 |
| --- | --- | --- | --- |
| MD5 | 已被证实可构造碰撞 | 快 | 禁用（秒传碰撞=拿别人文件） |
| **SHA-256（本章）** | 当前安全 | 慢约 2 倍 | 生产答案，配大小双判定 |

前端纯 JS 增量 SHA-256 分块读（10MB/块）流式 update 算整文件指纹（与服务端 `FileHasher.sha256` 同算法），进度条展示；不使用 `crypto.subtle` 一次性 digest 是为了避免大文件整块读入内存。降级方案（超大文件对延迟敏感）：`首分片 + 尾分片 + 大小` 快速指纹——精度换速度，秒传命中率略降但不误传。

## 四、生产 Checklist

- [ ] multipart 上限按分片大小配置（本章 10MB 分片 + 20MB 上限）
- [ ] 过期会话定时清理（tmp 目录扫描 + create_time 超 24h 删除）
- [ ] 磁盘容量监控与告警（uploads/tmp 是事故高发区）
- [ ] hash 校验失败的会话隔离排查（不要静默删除）
- [ ] 下载接口鉴权（本章用 token 查询参数，生产加签名 URL 或 token header）
- [ ] 大文件场景评估对象存储直传（STS 签名 URL），应用层只做元数据
