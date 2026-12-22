package com.atguigu.java.ai.langchain4j.listener;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * 模型调用监听：记录每次模型请求、响应、错误、耗时与 token 用量，用于排查问题与观测成本。
 */
@Component
@Slf4j
public class ModelUsageAdvisor implements BaseAdvisor {

    /** 请求开始时间在 context 里的 key：before 写入、after 取出算耗时 */
    private static final String START_TIME_KEY = "startTime";

    /**
     * 挂到 ChatClient 上的监听器。定义成 Bean 后，配置类里的 Agent 会默认把它接进来。
     */
    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain advisorChain) {
        // 记下开始时间，供 after 计算本轮耗时
        log.info("模型请求：消息数={}", request.prompt().getInstructions().size());
        return request.mutate().context(START_TIME_KEY, System.currentTimeMillis()).build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain advisorChain) {
        // 用 before 存的开始时间算耗时；token 用量直接取自响应
        Object start = response.context().get(START_TIME_KEY);
        long cost = start instanceof Long time ? System.currentTimeMillis() - time : -1;
        ChatResponse chatResponse = response.chatResponse();
        Usage usage = chatResponse == null || chatResponse.getMetadata() == null
                ? null
                : chatResponse.getMetadata().getUsage();
        if (usage == null) {
            log.info("模型响应：耗时={}ms，token 用量未知", cost);
        } else {
            log.info("模型响应：耗时={}ms，token 总量={}（输入 {} / 输出 {}）",
                    cost, usage.getTotalTokens(), usage.getPromptTokens(), usage.getCompletionTokens());
        }
        return response;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
