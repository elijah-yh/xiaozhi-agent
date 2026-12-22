package com.atguigu.java.ai.langchain4j.config;

import com.alibaba.cloud.ai.model.RerankModel;
import com.atguigu.java.ai.langchain4j.rag.DepartmentExtractor;
import com.atguigu.java.ai.langchain4j.rag.RagService;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 配置：Milvus 向量库由 starter 按 spring.ai.vectorstore.milvus 自动配置，
 * 这里只组装检索服务和相似度阈值。
 */
@Configuration
public class RagConfig {

    /**
     * 检索相似度阈值：Milvus 的余弦分数原生是 cos∈[-1,1]，0.2 即要求 cos ≥ 0.2；
     * 原 LangChain4j 的 minScore(0.6) 是 (cos+1)/2 的口径，0.6 恰好等价 cos ≥ 0.2。
     */
    public static final double SIMILARITY_THRESHOLD = 0.2;

    @Bean
    RagService ragService(VectorStore vectorStore, DepartmentExtractor departmentExtractor, RerankModel rerankModel) {
        return new RagService(vectorStore, departmentExtractor, rerankModel);
    }
}
