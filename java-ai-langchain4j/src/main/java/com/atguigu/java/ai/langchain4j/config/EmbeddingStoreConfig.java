package com.atguigu.java.ai.langchain4j.config;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

@Configuration
public class EmbeddingStoreConfig {

    @Autowired
    private EmbeddingModel embeddingModel;

    @Bean
    public EmbeddingStore<TextSegment> embeddingStore() {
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
