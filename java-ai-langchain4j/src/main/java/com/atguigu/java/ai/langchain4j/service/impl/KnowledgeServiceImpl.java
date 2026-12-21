package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    /** 默认知识库目录：仓库内 knowledge 文件夹，换仓库位置时只改这一行 */
    private static final String DEFAULT_DOC_DIR =
            "D:/ruanJianAnZhuang/IDEA/workspace/xiaozhi-agent/java-ai-langchain4j/knowledge";

    /** 默认灌库文档：医院信息 + 科室信息 + 9 个科室，文件名「XX科.md」会自动带上 department 元数据 */
    private static final List<String> DEFAULT_DOC_FILES = List.of(
            "医院信息.md",
            "科室信息.md",
            "神经内科.md",
            "心内科.md",
            "呼吸内科.md",
            "消化内科.md",
            "骨科.md",
            "儿科.md",
            "眼科.md",
            "皮肤科.md",
            "妇产科.md");

    @Autowired
    private EmbeddingStore<TextSegment> embeddingStore;

    @Autowired
    private EmbeddingModel embeddingModel;

    /**
     * 把知识文档灌入向量库（RAG 的「备料」步骤）：读文件 → 切分 → 转向量 → 存库，之后 Agent 才能检索到。
     */
    @Override
    public void upload(List<String> filePaths) {
        // 没传路径就用默认的 11 份知识库文档
        boolean useDefault = filePaths == null || filePaths.isEmpty();
        List<String> paths = useDefault
                ? DEFAULT_DOC_FILES.stream().map(name -> DEFAULT_DOC_DIR + "/" + name).toList()
                : filePaths;
        log.info("知识库上传开始，来源={}，文档数量={}", useDefault ? "默认" : "请求参数", paths.size());

        long start = System.currentTimeMillis();
        List<Document> documents = new ArrayList<>();
        for (String path : paths) {
            log.info("加载知识库文档：{}", path);
            // 按路径把 md 文件读成 Document，并补上检索用的元数据（来源文件、所属科室）
            documents.add(loadWithMetadata(path));
        }

        // 幂等：先清空向量库旧数据，再全量重灌，重复上传不会累积出重复向量
        embeddingStore.removeAll();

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

    /**
     * 加载文档并补检索元数据：source=来源文件名，department=所属科室（文件名「XX科.md」时提取）。
     * 元数据会随切分继承到每个片段上，供检索时按来源/科室过滤与溯源。
     */
    private Document loadWithMetadata(String path) {
        Document document = FileSystemDocumentLoader.loadDocument(path);
        String fileName = Path.of(path).getFileName().toString();
        Metadata metadata = document.metadata().copy()
                .put("source", fileName);
        String department = extractDepartment(fileName);
        if (department != null) {
            metadata.put("department", department);
        }
        return Document.from(document.text(), metadata);
    }

    /**
     * 从文件名提取科室：约定科室文档命名为「XX科.md」，其余文档（医院信息、科室信息）无科室归属，返回 null。
     */
    private String extractDepartment(String fileName) {
        if (fileName.endsWith("科.md")) {
            return fileName.substring(0, fileName.length() - 3);
        }
        return null;
    }
}
