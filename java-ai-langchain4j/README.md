# 硅谷小智（医疗版）— `java-ai-langchain4j`

仅保留实战项目核心代码（已清理教学演示类、示例提示词和无关测试），基于 Spring Boot 3.2.6 + LangChain4j 1.0.0-beta3。

## 一、项目结构

```text
java-ai-langchain4j/
├── knowledge/                         # RAG 医院知识库（占位示例，可替换为真实资料）
│   ├── 医院信息.md
│   ├── 科室信息.md
│   └── 神经内科.md
├── sql/
│   └── init.sql                       # MySQL guiguxiaozhi 库与 appointment 表
├── src/main/java/com/atguigu/java/ai/langchain4j/
│   ├── XiaozhiApp.java                # 启动类
│   ├── assistant/XiaozhiAgent.java    # 硅谷小智智能体接口（流式 + 记忆 + 工具 + RAG）
│   ├── bean/                          # ChatForm, ChatMessages
│   ├── config/                        # EmbeddingStoreConfig, XiaozhiAgentConfig
│   ├── controller/XiaozhiController.java
│   ├── entity/Appointment.java
│   ├── mapper/AppointmentMapper.java
│   ├── service/                       # AppointmentService, AppointmentServiceImpl
│   ├── store/MongoChatMemoryStore.java
│   └── tools/AppointmentTools.java
├── src/main/resources/
│   ├── application.properties         # 服务、阿里百炼、MongoDB、MySQL 配置
│   ├── mapper/AppointmentMapper.xml
│   └── zhaozhi-prompt-template.txt    # 系统提示词模板
└── src/test/java/com/atguigu/java/ai/langchain4j/
    └── KnowledgeUploadTest.java       # 将 knowledge/ 文档上传到 Pinecone
```

## 二、运行步骤

1. **配置环境变量**
   - `DASH_SCOPE_API_KEY`：阿里云百炼 API Key（必填）
   - `PINECONE_API_KEY`：Pinecone API Key（必填）
2. **初始化数据库**
   - MySQL 执行 `sql/init.sql`，按需修改 `application.properties` 中的账号密码（默认 `root` / `123456`）
   - 启动本地 MongoDB（`mongodb://localhost:27017/chat_memory_db`）
3. **上传知识库到 Pinecone**
   - 运行 `KnowledgeUploadTest#uploadKnowledgeLibrary`
4. **启动后端**
   - 运行 `XiaozhiApp`（端口 `8080`，Knife4j 接口文档：`http://localhost:8080/doc.html`）
5. **启动前端**
   - 进入同级目录 `../xiaozhi-ui`，执行 `npm.cmd run dev`（端口 `5173`，自动代理 `/xiaozhi` 到 `http://localhost:8080`）
