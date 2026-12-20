package com.atguigu.java.ai.langchain4j.listener;

import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 模型调用监听：记录每次模型请求、响应、错误、耗时与 token 用量，用于排查问题与观测成本。
 */
@Configuration
@Slf4j
public class ChatModelListenerConfig {

    /** 请求开始时间在 attributes 里的 key：onRequest 写入、onResponse 取出算耗时 */
    private static final String START_TIME_KEY = "startTime";

    /**
     * 挂到 ChatModel 上的监听器。定义成 Bean 后，DashScope 的 qwen 模型会自动把它接进来。
     */
    @Bean
    ChatModelListener chatModelListener() {
        return new ChatModelListener() {
            @Override
            public void onRequest(ChatModelRequestContext requestContext) {
                // 记下开始时间，供 onResponse 计算本轮耗时
                requestContext.attributes().put(START_TIME_KEY, System.currentTimeMillis());
                log.info("模型请求：消息数={}", requestContext.chatRequest().messages().size());
            }

            @Override
            public void onResponse(ChatModelResponseContext responseContext) {
                // 用 onRequest 存的开始时间算耗时；token 用量直接取自响应
                Long start = (Long) responseContext.attributes().get(START_TIME_KEY);
                long cost = start == null ? -1 : System.currentTimeMillis() - start;
                TokenUsage usage = responseContext.chatResponse().tokenUsage();
                log.info("模型响应：耗时={}ms，token 总量={}（输入 {} / 输出 {}）",
                        cost, usage.totalTokenCount(), usage.inputTokenCount(), usage.outputTokenCount());
            }

            @Override
            public void onError(ChatModelErrorContext errorContext) {
                log.error("模型调用出错：{}", errorContext.error().getMessage());
            }
        };
    }
}
