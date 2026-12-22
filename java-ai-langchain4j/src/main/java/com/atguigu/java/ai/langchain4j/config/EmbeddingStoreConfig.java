package com.atguigu.java.ai.langchain4j.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.milvus.MilvusEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeServerlessIndexConfig;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 向量库配置：Pinecone 和 Milvus 两套实现二选一，由 vector-store.provider 控制。
 * milvus（默认）：走 Zilliz Cloud；pinecone：走原来的 Pinecone 索引。
 * 两个 Bean 返回同一类型，Spring 只会创建当前选中的那个，业务代码按类型注入即可。
 */
@Configuration
public class EmbeddingStoreConfig {

    @Autowired
    private EmbeddingModel embeddingModel;

    @Value("${pinecone.api-key}")
    private String pineconeApiKey;

    @Value("${milvus.token}")
    private String milvusToken;

    /**
     * Pinecone 向量库（可选）：vector-store.provider=pinecone 时启用。
     * 知识上传时切成片段、转成向量后存进来；用户提问时检索器也来这里比对相似度。
     */
    @Bean
    @ConditionalOnProperty(name = "vector-store.provider", havingValue = "pinecone")
    public EmbeddingStore<TextSegment> pineconeEmbeddingStore() {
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

    /**
     * Milvus / Zilliz Cloud 向量库（默认）：vector-store.provider=milvus 或未配置时启用。
     * token 从环境变量读取；集群地址、库名、collection 固定写在代码里；首次启动时 collection 不存在会自动创建并建索引。
     * 当前只读验证阶段不要启动应用，避免自动创建 collection。
     */
    @Bean
    @ConditionalOnProperty(name = "vector-store.provider", havingValue = "milvus", matchIfMissing = true)
    public EmbeddingStore<TextSegment> milvusEmbeddingStore() {
        return MilvusEmbeddingStore.builder()
                // Zilliz Cloud 集群地址、API Key；不显式指定 databaseName，
                // 请求不带库名，由服务端用集群默认库；显式传 "default" 会被 RBAC 拒绝（PrivilegeSearch）
                .uri("https://in03-84be745d003639a.serverless.ali-cn-hangzhou.cloud.zilliz.com.cn")
                .token(milvusToken)
                // collection 相当于「表」，名字按业务知识库命名
                .collectionName("xiaozhi_knowledge")
                // 向量维度必须和 embeddingModel 输出一致
                .dimension(embeddingModel.dimension())
                // Zilliz Cloud 托管索引，交给服务端按数据规模选择
                .indexType(IndexType.AUTOINDEX)
                // 文本向量用余弦相似度，和检索器打分口径一致
                .metricType(MetricType.COSINE)
                // 写入后立即 flush，保证上传知识后马上能检索到
                .autoFlushOnInsert(true)
                .build();
    }

}
