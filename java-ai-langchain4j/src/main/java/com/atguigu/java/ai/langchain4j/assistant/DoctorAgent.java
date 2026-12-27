package com.atguigu.java.ai.langchain4j.assistant;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/**
 * 医生信息咨询 Agent：只负责医生档案检索与回答，不挂挂号工具。
 * 由意图路由把医生信息类问题分派给它，和医学咨询共用会话记忆。
 */
@AiService(
        wiringMode = EXPLICIT, // 显式装配：下面引用的 Bean 名必须和配置类里的方法名一致
        streamingChatModel = "qwenStreamingChatModel", // 流式输出，前端边收边显示
        chatMemoryProvider = "chatMemoryProviderSummary", // 和主 Agent 共用记忆，切换意图后上下文不断
        retrievalAugmentor = "retrievalAugmentorDoctor" // 医生专用检索管线，不用原来的 retrievalAugmentorXiaozhi
)
public interface DoctorAgent {

    /**
     * 发起一轮医生信息对话，返回流式文本。
     * memoryId 用来读取会话范围和聊天记忆；userMessage 是用户本轮问题。
     */
    @SystemMessage(fromResource = "doctor-agent-prompt.txt")
    Flux<String> chat(@MemoryId Long memoryId, @UserMessage String userMessage);
}
