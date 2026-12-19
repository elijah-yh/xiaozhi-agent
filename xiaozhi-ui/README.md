# 智医云诊（医疗版）前端工程 — `xiaozhi-ui`

基于 Vue 3 + Vite 编写的流式对话前端，对接 Spring Boot 后端 `POST /xiaozhi/chat`（`text/stream;charset=utf-8`）。

## 运行方式

> 前提：本机已安装 Node.js（文档推荐 Node 18+）。

```powershell
# 1. 配置淘宝 npm 镜像（与文档第十五章一致，可选）
npm config set registry https://registry.npmmirror.com

# 2. 进入前端目录安装依赖并启动
cd xiaozhi-ui
npm i
npm run dev
```

启动后访问 `http://localhost:5173`，Vite 会自动把 `/xiaozhi` 请求代理到 `http://localhost:8080`。
