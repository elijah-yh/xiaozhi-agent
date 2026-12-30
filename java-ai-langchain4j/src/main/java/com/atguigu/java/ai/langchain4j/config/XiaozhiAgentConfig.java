package com.atguigu.java.ai.langchain4j.config;

import com.atguigu.java.ai.langchain4j.memory.SummarizingChatMemory;
import com.atguigu.java.ai.langchain4j.rag.DepartmentExtractor;
import com.atguigu.java.ai.langchain4j.store.MongoChatMemoryStore;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.scoring.ScoringModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.aggregator.ReRankingContentAggregator;
import dev.langchain4j.rag.content.injector.DefaultContentInjector;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Agent 的核心组件配置：会话记忆（摘要压缩和不压缩两套）和 RAG 内容检索（从知识库找资料）。
 * 这些 Bean 会被 Agent 接口通过名字引用。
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

    @Autowired
    private ChatModel chatModel;

    /**
     * 不压缩的会话记忆：只保留最近 20 条，超窗直接丢弃最旧消息。
     * 三个 Agent 的 chatMemoryProvider 统一写同一个 Bean 名，换名就能切换整套记忆策略。
     */
    @Bean
    ChatMemoryProvider chatMemoryProviderNoSummary() {
        return memoryId -> MessageWindowChatMemory.builder()
                .id(memoryId)
                // 只保留最近 20 条消息，太早的会被挤掉，防止提示词越撑越长
                .maxMessages(20)
                // 记忆存到 MongoDB 而不是内存，服务重启后还能找回历史
                .chatMemoryStore(mongoChatMemoryStore)
                .build();
    }

    /**
     * 带 LLM 摘要压缩的会话记忆：消息超过 20 条时，把较早消息压成摘要，最近 10 条原样保留。
     */
    @Bean
    ChatMemoryProvider chatMemoryProviderSummary() {
        return memoryId -> new SummarizingChatMemory(
                // memoryId 由前端请求传入，每个会话用自己的记忆，互不串台
                memoryId,
                // 超窗压缩用非流式模型，只做一次摘要，不参与对用户的流式输出
                chatModel,
                // 记忆存到 MongoDB 而不是内存，服务重启后还能找回历史
                mongoChatMemoryStore,
                // 最多保留 20 条；超过后把较早消息摘要压缩，最近 10 条原样保留
                20,
                10);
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
                // 检索的向量库，由 vector-store.provider 决定：默认 Milvus，可切回 Pinecone
                .embeddingStore(embeddingStore)
                // 最多取 5 条最相关的知识片段，给模型更足上下文，也为评测算 Hit@3/MRR 铺路
                .maxResults(5)
                // 相似度低于 0.6 的片段丢掉；Milvus 余弦分数会换算成 (cos+1)/2，0.6 相当于 cos ≥ 0.2
                .minScore(0.6)
                // 动态元数据过滤：先从问题里抠出科室，命中就只在该科室片段里检索；抠不出则全库检索
                .dynamicFilter(query -> departmentExtractor.departmentFilter(query.text()))
                .build();
    }

    /**
     * 配置 RAG 完整管线：检索（初筛 5 条）→ 重排（rerank 重新打分取 Top 3）→ 注入提示词。
     * 加了重排后，Agent 要绑这个管线（retrievalAugmentor），不再只绑单个检索器。
     */
    @Bean
    RetrievalAugmentor retrievalAugmentorXiaozhi(
            @Qualifier("contentRetrieverXiaozhiPincone") ContentRetriever contentRetrieverXiaozhiPincone,
            ScoringModel scoringModel) {
        return DefaultRetrievalAugmentor.builder()
                // 第一步：初筛，问题和文档都转成向量，按余弦相似度取最像的 5 条
                .contentRetriever(contentRetrieverXiaozhiPincone)
                // 第二步：重排，初筛的 5 条交给 rerank 模型重新打分排序，取相关性最高的 3 条
                .contentAggregator(ReRankingContentAggregator.builder()
                        .scoringModel(scoringModel)
                        .maxResults(3)
                        .minScore(0.12)
                        .build())
                // 第三步：注入，把检索到的片段拼进提示词。默认注入器只拼片段正文，
                // 这里显式指定一个配置了元数据的注入器，让来源文件名和科室也随正文拼上，模型才能注明出处
                .contentInjector(DefaultContentInjector.builder()
                        // 指定要拼进提示词的元数据键：灌库时已写进每个片段，注入时缀在正文前；片段里没有的键自动跳过
                        .metadataKeysToInclude(List.of("source", "department"))
                        .build())
                .build();
    }
}
