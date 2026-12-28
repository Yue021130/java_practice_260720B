# 第52章：大文件分片上传与断点续传实战（前后端完整闭环）

## 一、业务背景

大文件整体 multipart 上传的三个死穴：单请求内存/超时撑不住、断了就全重来、传重复文件全量浪费带宽。本章依据 `docs/` 原文档落地**生产标准分片协议**：init（秒传判定/续传状态）→ chunk（幂等）→ complete（合并+hash 校验+原子落库），前端增量 SHA-256 分块算指纹、3 并发上传、暂停/继续就是断线续传。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + NIO FileChannel 合并 |
| 指纹 | 前后端统一 SHA-256：前端纯 JS 增量分块计算，服务端流式校验 |
| 存储 | MyBatis-Plus + MySQL 8.0（upload_session / file_record）；文件落 uploads/ |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus（内置纯 JS 增量 SHA-256） |

## 三、项目结构

```
52-chunk-upload-practice/
├── pom.xml
├── docs/（原文档 + chunk-upload-design.md + sql/schema.sql）
├── src/main/java/com/example/cup/
│   ├── CupApplication.java
│   ├── upload/                        # 【本章核心】
│   │   ├── UploadService.java         # init/chunk/complete 协议实现
│   │   └── FileHasher.java            # SHA-256 流式（不全量进内存）
│   ├── entity/UploadSession.java + FileRecord.java
│   └── controller/UploadController.java
└── web/                               # 上传实验室：选文件→算指纹→并发上传→暂停续传
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/upload/init | 秒传判定 + 续传状态（返回已传分片索引） |
| POST | /api/upload/chunk | 分片上传（multipart；已存在跳过=幂等） |
| POST | /api/upload/complete | 合并 + hash 校验 + 原子 rename 落正式目录 |
| GET | /api/upload/files | 已完成文件列表 |
| GET | /api/upload/files/{id}/download | 下载 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验路径：① 选 50MB+ 文件 → 算指纹（进度条）→ 开始上传；② 中途点「暂停」→「继续」→ init 恢复已传索引，只补缺失分片；③ 传完再选**同一文件** → 秒传提示（hash 命中已有文件）。

## 六、核心场景说明

### 6.1 分片上传协议（生产标准三接口）

| 接口 | 职责边界 |
| --- | --- |
| init | 不碰内容：秒传判定 → 会话复用/新建 → 返回已传索引（续传驱动数据） |
| chunk | 幂等写入：单分片已存在即跳过；索引越界拒绝 |
| complete | 分片齐全校验 → FileChannel 按序合并 → **整文件 hash 校验** → 原子 rename → 落库 → 清临时 |

### 6.2 断点续传的状态机

前端不持久化任何状态：暂停/断网/关页后，重新选同一文件 → init 查会话（同用户同 hash）→ 服务端扫描临时目录返回已传索引 → 前端只发缺失分片。**状态全部在服务端**，前端是「无状态的恢复者」。

### 6.3 秒传

`file_hash + size` 双判定命中已完成文件 → init 直接返回 fileId，零字节传输。SHA-256 空间 + 大小双判定把理论碰撞面压到安全区间。

### 6.4 合并的原子性

合并先写 `merged.tmp`（tmp 目录），hash 校验通过后才 `ATOMIC_MOVE` 到正式目录——中断的合并留下半成品也不会污染正式文件，重跑 complete 覆盖重写即可。

## 七、八股速记

1. **协议设计**：init/chunk/complete 职责边界——init 不碰内容、chunk 幂等、complete 才动真相。
2. **断点续传**：服务端是状态唯一事实源，前端无状态恢复。
3. **秒传**：SHA-256（抗碰撞）+ 大小双判定；大文件 hash 计算成本用分块读取摊平。
4. **并发与背压**：3~5 并发分片（更多收益递减且抢带宽），每分片独立重试。
5. **合并原子性**：tmp → 校验 → ATOMIC_MOVE；半成品不污染正式文件。
6. **临时目录治理**：过期会话 cron 清理 + 磁盘容量监控（uploads/tmp 是事故高发区）。
7. **为什么不整体 multipart**：单请求内存/超时/重试粒度全失控——分片的意义是把单请求变小。
8. **指纹取舍**：整文件 SHA-256 稳但慢（1GB 约 3~5 秒前端分块算）；可用「首+尾分片+大小」快速指纹降级，精度换速度。

详见 **docs/chunk-upload-design.md**。

## 八、测试验证

```bash
mvn clean test   # 11 例：hasher 3（确定性/差异/1MB 对照）+ 协议 6（秒传/续传索引/幂等/越界/缺片拒绝/完整链路原子落库）
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>
