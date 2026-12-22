package com.atguigu.java.ai.langchain4j.service;

import com.atguigu.java.ai.langchain4j.rag.RagService;
import com.atguigu.java.ai.langchain4j.router.IntentRouter;
import com.atguigu.java.ai.langchain4j.router.IntentType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * 对话编排：先由意图路由分诊，再把本轮输入分派给对应的 Agent。
 */
@Slf4j
@Service
public class ChatService {

    @Autowired
    private IntentRouter intentRouter;

    @Autowired
    private ChatClient medicalConsultAgent;

    @Autowired
    private ChatClient appointmentAgent;

    @Autowired
    private ChatClient xiaozhiAgent;

    @Autowired
    private RagService ragService;

    /**
     * 接收一轮用户输入，按意图分派给对应的 Agent，并把流式结果原样返回。
     */
    public Flux<String> chat(Long memoryId, String message) {
        // 1. 分类：判断本轮属于哪类意图；分类调用失败（超时、返回不在枚举内等）时按兜底意图处理，不让整轮对话挂掉
        IntentType intent;
        try {
            intent = intentRouter.classify(message);
        } catch (Exception e) {
            log.warn("意图分类失败，按 OTHER 兜底，memoryId={}", memoryId, e);
            intent = IntentType.OTHER;
        }
        log.info("意图路由：memoryId={}, intent={}", memoryId, intent);

        // 2. 分派：医学咨询只走知识库，预约挂号只走挂号工具，其余交给全能力 Agent 兜底（保留联网搜索等）
        // 3. 透传：Flux 原样返回，用户看到的是边生成边推送的流式回答
        return switch (intent) {
            case MEDICAL_CONSULT -> chatWithRag(medicalConsultAgent, "medical-consult-prompt.txt", memoryId, message);
            case APPOINTMENT -> chat(appointmentAgent, "appointment-agent-prompt.txt", memoryId, message);
            default -> chatWithRag(xiaozhiAgent, "zhaozhi-prompt-template.txt", memoryId, message);
        };
    }

    /**
     * 带知识库检索的对话：先从向量库找资料拼进提问，再交给 Agent 流式回答。
     */
    private Flux<String> chatWithRag(ChatClient agent, String promptResource, Long memoryId, String message) {
        return agent.prompt()
                .system(systemPrompt(promptResource))
                .user(ragService.augment(message))
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, String.valueOf(memoryId)))
                .stream()
                .content();
    }

    /**
     * 不检索的对话：直接把系统提示词和用户问题交给 Agent 流式回答。
     */
    private Flux<String> chat(ChatClient agent, String promptResource, Long memoryId, String message) {
        return agent.prompt()
                .system(systemPrompt(promptResource))
                .user(message)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, String.valueOf(memoryId)))
                .stream()
                .content();
    }

    /**
     * 读系统提示词文件（和原 @SystemMessage 读同一份 txt），并把日期占位符换成今天的日期。
     */
    private static String systemPrompt(String resource) {
        try (InputStream inputStream = new ClassPathResource(resource).getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("{{current_date}}", LocalDate.now().toString());
        } catch (IOException e) {
            throw new UncheckedIOException("读取提示词失败：" + resource, e);
        }
    }
}
