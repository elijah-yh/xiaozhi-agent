package com.atguigu.java.ai.langchain4j.assistant;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/**
 * 预约挂号 Agent：只负责查号源、预约、取消（本地挂号工具），不挂 RAG 和联网搜索；
 * C3 编排时由意图路由把「预约挂号」分派给它，与 XiaozhiAgent 共用同一份会话记忆。
 */
@AiService(
        wiringMode = EXPLICIT,
        streamingChatModel = "qwenStreamingChatModel", // 流式输出，前端边收边显示
        chatMemoryProvider = "chatMemoryProviderXiaozhi", // 与主 Agent 共用记忆，切换意图后上下文不断
        tools = "appointmentTools" // 只挂本地挂号工具，不挂 MCP
)
public interface AppointmentAgent {

    @SystemMessage(fromResource = "appointment-agent-prompt.txt")
    Flux<String> chat(@MemoryId Long memoryId, @UserMessage String userMessage);
}