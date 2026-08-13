# KnowFlow

KnowFlow 是一个基于 RAG（Retrieval-Augmented Generation）的 AI 知识库管理系统，支持文档上传、解析、向量化检索、知识库问答、多租户权限控制和实时对话。

## 技术栈

后端使用 Java 17、Spring Boot 3.4.2、Spring Data JPA、Spring Security、Redis、Elasticsearch、Kafka、MinIO、Apache Tika、WebSocket 与 Maven。前端使用 Vue 3、TypeScript、Vite、Naive UI、Pinia、Vue Router、UnoCSS 与 pnpm。

## 项目结构

```text
KnowFlow/
├── src/                    # Spring Boot 后端
├── frontend/               # Vue 3 前端
├── docs/                   # 部署与数据库资料
├── scripts/                # 辅助脚本
├── pom.xml
└── README.md
```

后端主包为 `com.knowflow`，应用入口为 `KnowFlowApplication`。

## 本地运行

准备 Java 17、Maven、Node.js、pnpm、MySQL、Redis、Elasticsearch、Kafka 和 MinIO，并根据 `.env.example` 与 `src/main/resources/application*.yml` 配置本地环境。

后端：

```bash
mvn spring-boot:run
```

前端：

```bash
cd frontend
pnpm install
pnpm dev
```

## License

见项目根目录 `LICENSE`。
