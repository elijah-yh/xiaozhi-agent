package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.splitter.DocumentByParagraphSplitter;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.HuggingFaceTokenCountEstimator;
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

    /**
     * 把知识文档灌入向量库（RAG 的「备料」步骤）：读文件 → 切分 → 转向量 → 存库，之后 Agent 才能检索到。
     */
    @Override
    public void upload(List<String> filePaths) {
        // 没传路径就用默认的 3 份知识库文档
        boolean useDefault = filePaths == null || filePaths.isEmpty();
        List<String> paths = useDefault ? DEFAULT_DOC_PATHS : filePaths;
        log.info("知识库上传开始，来源={}，文档数量={}", useDefault ? "默认" : "请求参数", paths.size());

        long start = System.currentTimeMillis();
        List<Document> documents = new ArrayList<>();
        for (String path : paths) {
            log.info("加载知识库文档：{}", path);
            // 按路径把 md 文件读成 Document
            documents.add(FileSystemDocumentLoader.loadDocument(path));
        }

        // 自定义文档分割器：按段落切，每片不超过 300 token，重叠 30 token 保证连贯
        // 注意：重叠只在段落超长需二次切时生效；段落总长小于上限时不会有重叠
        // 第三个参数是「尺子」：HuggingFace 用公开 BERT 词表按 token 计数，属通用口径——不绑定模型厂商、免 apiKey、离线可用，量出的是近似值；
        // 不传第三参则退化为按字符数；若要精确对口某模型族，可换对应 estimator（如 QwenTokenCountEstimator，已在 dashscope 依赖中）
        DocumentByParagraphSplitter documentSplitter = new DocumentByParagraphSplitter(
                300,
                30,
                new HuggingFaceTokenCountEstimator()); // token 分词器：按 token 计算
        // Ingestor 内部自动完成：切分片段 → 调 embeddingModel 转向量 → 写入 embeddingStore，
        // 这就是 RAG「知识入库」的完整动作，不需要我们手动切片
        EmbeddingStoreIngestor.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .documentSplitter(documentSplitter)
                .build()
                .ingest(documents);

        log.info("知识库上传完成，耗时={}ms", System.currentTimeMillis() - start);
    }
}
