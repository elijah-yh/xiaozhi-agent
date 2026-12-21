package com.atguigu.java.ai.langchain4j.assistant;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/**
 * 医学咨询 Agent：只负责知识库问答（检索 + 重排 + 引用），不挂挂号工具和联网搜索；
 * C3 编排时由意图路由把「医学咨询」分派给它，与 XiaozhiAgent 共用同一份会话记忆。
 */
@AiService(
        wiringMode = EXPLICIT,
        streamingChatModel = "qwenStreamingChatModel", // 流式输出，前端边收边显示
        chatMemoryProvider = "chatMemoryProviderSummary", // 与主 Agent 共用记忆，切换意图后上下文不断
        retrievalAugmentor = "retrievalAugmentorXiaozhi" // 只挂 RAG：检索 + 重排 + 注入来源标签
)
public interface MedicalConsultAgent {

    @SystemMessage(fromResource = "medical-consult-prompt.txt")
    Flux<String> chat(@MemoryId Long memoryId, @UserMessage String userMessage);
}