package com.atguigu.java.ai.langchain4j.config;

import com.atguigu.java.ai.langchain4j.rag.DepartmentExtractor;
import com.atguigu.java.ai.langchain4j.store.MongoChatMemoryStore;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 的两个核心组件配置：会话记忆（多轮对话上下文）和 RAG 内容检索（从知识库找资料）。
 * 这两个 Bean 会被 XiaozhiAgent 接口通过名字引用。
 */
@Configuration
public class XiaozhiAgentConfig {

    @Autowired
    private MongoChatMemoryStore mongoChatMemoryStore;

    @Autowired
    private EmbeddingStore<TextSegment> embeddingStore;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Autowired
    private DepartmentExtractor departmentExtractor;

    /**
     * 配置会话记忆提供者：按 memoryId 为每个会话创建独立的记忆窗口，让 Agent 记得之前聊过什么。
     */
    @Bean
    ChatMemoryProvider chatMemoryProviderXiaozhi() {
        return memoryId -> MessageWindowChatMemory.builder()
                // memoryId 由前端请求传入，每个会话用自己的记忆，互不串台
                .id(memoryId)
                // 只保留最近 20 条消息，太早的会被挤掉，防止提示词越撑越长
                .maxMessages(20)
                // 记忆存到 MongoDB 而不是内存，服务重启后还能找回历史
                .chatMemoryStore(mongoChatMemoryStore)
                .build();
    }

    /**
     * 配置 RAG 内容检索器：用户提问时先从向量库搜出相关知识片段，连同问题一起交给大模型，
     * 让回答依据知识库原文，而不是凭空编。
     */
    @Bean
    ContentRetriever contentRetrieverXiaozhiPincone() {
        return EmbeddingStoreContentRetriever
                .builder()
                // 用同一个向量模型把用户问题编码成向量，才能和库里的文档向量比相似度
                .embeddingModel(embeddingModel)
                // 检索的向量库，即知识库上传时灌入的 Pinecone
                .embeddingStore(embeddingStore)
                // 最多取 5 条最相关的知识片段，给模型更足上下文，也为评测算 Hit@3/MRR 铺路
                .maxResults(5)
                // 相似度低于 0.85 的片段丢掉，作为拦无关内容的兜底阈值
                .minScore(0.85)
                // 动态元数据过滤：先从问题里抠出科室，命中就只在该科室片段里检索；抠不出则全库检索
                .dynamicFilter(query -> departmentExtractor.departmentFilter(query.text()))
                .build();
    }
}
