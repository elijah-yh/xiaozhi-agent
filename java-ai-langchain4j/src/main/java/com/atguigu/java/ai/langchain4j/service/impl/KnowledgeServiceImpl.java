package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final List<String> DEFAULT_DOC_PATHS = Arrays.asList(
            "C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/医院信息.md",
            "C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/科室信息.md",
            "C:/Users/91538/Desktop/xiaozhi-agent/java-ai-langchain4j/knowledge/神经内科.md");

    @Autowired
    private EmbeddingStore<TextSegment> embeddingStore;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Override
    public void upload(List<String> filePaths) {
        boolean useDefault = filePaths == null || filePaths.isEmpty();
        List<String> paths = useDefault ? DEFAULT_DOC_PATHS : filePaths;
        log.info("知识库上传开始，来源={}，文档数量={}", useDefault ? "默认" : "请求参数", paths.size());

        long start = System.currentTimeMillis();
        List<Document> documents = new ArrayList<>();
        for (String path : paths) {
            log.info("加载知识库文档：{}", path);
            documents.add(FileSystemDocumentLoader.loadDocument(path));
        }

        EmbeddingStoreIngestor.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .build()
                .ingest(documents);

        log.info("知识库上传完成，耗时={}ms", System.currentTimeMillis() - start);
    }
}
