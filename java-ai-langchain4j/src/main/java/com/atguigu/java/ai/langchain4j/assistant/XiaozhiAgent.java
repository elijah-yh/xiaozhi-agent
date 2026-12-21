package com.atguigu.java.ai.langchain4j.assistant;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/**
 * Agent 的核心接口：只声明「对话」这一个方法，LangChain4j 自动生成实现，
 * 把大模型、记忆、工具、知识库检索这些能力串起来。
 */
@AiService(
        wiringMode = EXPLICIT, // 显式装配：下面引用的 Bean 名字必须和配置类里的方法名对得上
        streamingChatModel = "qwenStreamingChatModel", // 流式对话模型（百炼 qwen-plus），才能一个字一个字返回
        chatMemoryProvider = "chatMemoryProviderSummary", // 会话记忆，让 Agent 记得多轮对话上下文
        tools = "appointmentTools", // 本地工具：预约挂号等业务方法，Agent 判断需要时会自己调用
        toolProvider = "mcpToolProvider", // MCP 工具：智谱联网搜索，按标准协议动态挂载的远程工具
        retrievalAugmentor = "retrievalAugmentorXiaozhi" // RAG 完整管线：检索 + 重排 + 注入，回答前先从知识库找资料
)
public interface XiaozhiAgent {

    /**
     * 发起一轮对话，返回流式文本（Flux 持续推送模型生成的内容，前端边收边显示）。
     */
    // @SystemMessage 从 zhaozhi-prompt-template.txt 读系统提示词，规定 Agent 的身份和行为边界
    @SystemMessage(fromResource = "zhaozhi-prompt-template.txt")
    // memoryId：会话 ID，Agent 用它找到对应记忆；userMessage：用户本轮输入的问题
    Flux<String> chat(@MemoryId Long memoryId, @UserMessage String userMessage);
}
