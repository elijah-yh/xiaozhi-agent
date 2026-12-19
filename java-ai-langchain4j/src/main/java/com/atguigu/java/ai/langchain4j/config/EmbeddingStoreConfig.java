package com.atguigu.java.ai.langchain4j.config;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeServerlessIndexConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

@Configuration
public class EmbeddingStoreConfig {

    @Autowired
    private EmbeddingModel embeddingModel;

    @Value("${pinecone.api-key}")
    private String pineconeApiKey;

    //基于Pinecone向量库配置
    @Bean
    public EmbeddingStore<TextSegment> embeddingStore() {
        // 创建向量存储
        EmbeddingStore<TextSegment> embeddingStore = PineconeEmbeddingStore.builder()
                .apiKey(pineconeApiKey)
                .index("xiaozhi-index") // 如果指定的索引不存在，将创建一个新的索引
                .nameSpace("xiaozhi-namespace") // 如果指定的名称空间不存在，将创建一个新的名称空间
                .createIndex(PineconeServerlessIndexConfig.builder()
                        .cloud("AWS") // 指定索引部署在 AWS 云服务上。
                        .region("us-east-1") // 指定索引所在的 AWS 区域为 us-east-1。
                        .dimension(embeddingModel.dimension()) // 指定索引的向量维度，该维度与 embeddingModel 生成的向量维度相同。
                        .build())
                .build();

        return embeddingStore;
    }


    //基于内置向量库配置
    @Bean
    public EmbeddingStore<TextSegment> embeddingStore1() {
        InMemoryEmbeddingStore<TextSegment> embeddingStore = new InMemoryEmbeddingStore<>();

        Document document1 = FileSystemDocumentLoader.loadDocument("C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/医院信息.md");
        Document document2 = FileSystemDocumentLoader.loadDocument("C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/科室信息.md");
        Document document3 = FileSystemDocumentLoader.loadDocument("C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/神经内科.md");
        List<Document> documents = Arrays.asList(document1, document2, document3);

        EmbeddingStoreIngestor.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .build()
                .ingest(documents);

        return embeddingStore;
    }
}
