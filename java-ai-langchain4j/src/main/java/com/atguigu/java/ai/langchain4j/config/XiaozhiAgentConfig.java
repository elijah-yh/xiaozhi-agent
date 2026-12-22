package com.atguigu.java.ai.langchain4j.config;

import com.atguigu.java.ai.langchain4j.listener.ModelUsageAdvisor;
import com.atguigu.java.ai.langchain4j.memory.SummarizingChatMemory;
import com.atguigu.java.ai.langchain4j.store.MongoChatMemoryStore;
import com.atguigu.java.ai.langchain4j.tools.AppointmentTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 的核心组件配置：会话记忆（带 LLM 摘要压缩）和三个 ChatClient（主 Agent、医学咨询、预约挂号）。
 * 这些 Bean 会被 ChatService 按名字引用。
 */
@Configuration
public class XiaozhiAgentConfig {

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private MongoChatMemoryStore mongoChatMemoryStore;

    @Autowired
    private AppointmentTools appointmentTools;

    @Autowired
    private SyncMcpToolCallbackProvider mcpToolCallbacks;

    /**
     * 带 LLM 摘要压缩的会话记忆：消息超过 20 条时，把较早消息压成摘要，最近 10 条原样保留。
     * 会话之间按 conversationId 隔离，记忆存到 MongoDB 而不是内存，服务重启后还能找回历史。
     */
    @Bean
    ChatMemory chatMemory() {
        return new SummarizingChatMemory(
                // 超窗压缩用非流式模型，只做一次摘要，不参与对用户的流式输出
                chatModel,
                // 记忆存到 MongoDB 而不是内存，服务重启后还能找回历史
                mongoChatMemoryStore,
                // 最多保留 20 条；超过后把较早消息摘要压缩，最近 10 条原样保留
                20,
                10);
    }

    /**
     * 主 Agent：挂会话记忆、本地挂号工具和 MCP 联网搜索，作为「其他」意图的全能力兜底。
     */
    @Bean
    ChatClient xiaozhiAgent(ChatMemory chatMemory, ModelUsageAdvisor modelUsageAdvisor) {
        return ChatClient.builder(chatModel)
                // 会话记忆：让 Agent 记得多轮对话上下文；监听器记录耗时和 token 用量
                .defaultAdvisors(modelUsageAdvisor, MessageChatMemoryAdvisor.builder(chatMemory).build())
                // 本地工具：预约挂号等业务方法，Agent 判断需要时会自己调用
                .defaultTools(appointmentTools)
                // MCP 工具：智谱联网搜索，按标准协议动态挂载的远程工具
                .defaultToolCallbacks(mcpToolCallbacks)
                .build();
    }

    /**
     * 医学咨询 Agent：只负责知识库问答（检索在 ChatService 里拼上下文），不挂挂号工具和联网搜索。
     */
    @Bean
    ChatClient medicalConsultAgent(ChatMemory chatMemory, ModelUsageAdvisor modelUsageAdvisor) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(modelUsageAdvisor, MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    /**
     * 预约挂号 Agent：只挂本地挂号工具，不挂 MCP。
     */
    @Bean
    ChatClient appointmentAgent(ChatMemory chatMemory, ModelUsageAdvisor modelUsageAdvisor) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(modelUsageAdvisor, MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(appointmentTools)
                .build();
    }
}
