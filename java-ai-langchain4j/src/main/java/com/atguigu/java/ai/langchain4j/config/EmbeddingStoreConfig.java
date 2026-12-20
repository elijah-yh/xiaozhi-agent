package com.atguigu.java.ai.langchain4j.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeServerlessIndexConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EmbeddingStoreConfig {

    @Autowired
    private EmbeddingModel embeddingModel;

    @Value("${pinecone.api-key}")
    private String pineconeApiKey;

    /**
     * 创建向量库（RAG 的知识存放处），当前用云端 Pinecone。
     * 知识上传时切成片段、转成向量后存进来；用户提问时检索器也来这里比对相似度。
     */
    @Bean
    public EmbeddingStore<TextSegment> embeddingStore() {
        // 创建向量存储；apiKey 从 application.yml 读取，不硬编码
        EmbeddingStore<TextSegment> embeddingStore = PineconeEmbeddingStore.builder()
                .apiKey(pineconeApiKey)
                // 索引和命名空间相当于「库」和「表」，不存在会自动创建
                .index("xiaozhi-index") // 如果指定的索引不存在，将创建一个新的索引
                .nameSpace("xiaozhi-namespace") // 如果指定的名称空间不存在，将创建一个新的名称空间
                // 索引不存在时按这里的配置创建
                .createIndex(PineconeServerlessIndexConfig.builder()
                        .cloud("AWS") // 指定索引部署在 AWS 云服务上。
                        .region("us-east-1") // 指定索引所在的 AWS 区域为 us-east-1。
                        // 向量维度必须和 embeddingModel 输出一致，否则存进去会报错
                        .dimension(embeddingModel.dimension()) // 指定索引的向量维度，该维度与 embeddingModel 生成的向量维度相同。
                        .build())
                .build();

        return embeddingStore;
    }

}
