package com.atguigu.java.ai.langchain4j.service.impl;

import com.atguigu.java.ai.langchain4j.rag.DoctorRegistry;
import com.atguigu.java.ai.langchain4j.rag.ImageTextExtractor;
import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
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
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    /** 默认知识库目录：仓库内 knowledge 文件夹，换仓库位置时只改这一行 */
    private static final String DEFAULT_DOC_DIR =
            "D:/ruanJianAnZhuang/IDEA/workspace/xiaozhi-agent/java-ai-langchain4j/knowledge";

    /** 默认灌库文档：医院信息 + 科室信息 + 9 个科室 md + 4 份多格式示例（pdf/docx/xlsx/png）+ 5 位医生档案；科室文档自动带 department，医生档案自动带 doctor_id */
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
            "妇产科.md",
            "妇产科.pdf",
            "眼科.docx",
            "皮肤科.xlsx",
            "儿科.png",
            "doctor/张建国.md",
            "doctor/王振华.md",
            "doctor/刘志强.md",
            "doctor/陈国栋.md",
            "doctor/杨海涛.md");

    private static final Set<String> TEXT_EXTENSIONS = Set.of(".md", ".txt");
    private static final Set<String> TIKA_EXTENSIONS = Set.of(
            ".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx");
    private static final Set<String> IMAGE_EXTENSIONS = Set.of(
            ".png", ".jpg", ".jpeg", ".bmp", ".webp");

    @Autowired
    private EmbeddingStore<TextSegment> embeddingStore;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Autowired
    private ImageTextExtractor imageTextExtractor;

    @Autowired
    private DoctorRegistry doctorRegistry;

    /**
     * 把知识文档灌入向量库（RAG 的「备料」步骤）：读文件 → 切分 → 转向量 → 存库，之后 Agent 才能检索到。
     */
    @Override
    public void upload(List<String> filePaths) {
        // 没传路径就用默认的知识库文档；默认列表里已经包含 doctor/ 下的五份医生档案
        boolean useDefault = filePaths == null || filePaths.isEmpty();
        List<String> paths = useDefault
                ? DEFAULT_DOC_FILES.stream().map(name -> DEFAULT_DOC_DIR + "/" + name).toList()
                : filePaths;
        log.info("知识库上传开始，来源={}，文档数量={}", useDefault ? "默认" : "请求参数", paths.size());

        long start = System.currentTimeMillis();
        List<Document> documents = new ArrayList<>();
        for (String path : paths) {
            log.info("加载知识库文档：{}", path);
            // 按路径把各类文档统一解析成 Document，并补上检索用的元数据（来源文件、所属科室）
            documents.add(loadWithMetadata(path));
        }

        // 幂等：先清空向量库旧数据，再全量重灌，重复上传不会累积出重复向量
        embeddingStore.removeAll();

        // 自定义文档分割器：按段落切，每片不超过 300 token，重叠 30 token 保证连贯
        // 切分顺序：先按段落切；段落超过 300 token 退化为按句子切；句子还超长再退化为按单词切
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
     * 加载文档并补检索元数据：source=来源文件名，department=所属科室，医生档案额外补 doc_type、doctor_id、doctor_name。
     * 元数据会随切分继承到每个片段上，供检索时按来源/科室/医生过滤与溯源。
     */
    private Document loadWithMetadata(String path) {
        Path filePath = Path.of(path);
        String fileName = filePath.getFileName().toString();
        String extension = extensionOf(fileName);

        // 按扩展名选择解析器：纯文本沿用原加载器，办公文档走 Tika，图片走多模态模型提取文字
        Document document;
        if (TEXT_EXTENSIONS.contains(extension)) {
            document = FileSystemDocumentLoader.loadDocument(path, new TextDocumentParser());
        } else if (TIKA_EXTENSIONS.contains(extension)) {
            try {
                document = FileSystemDocumentLoader.loadDocument(path, new ApacheTikaDocumentParser());
            } catch (RuntimeException e) {
                throw new IllegalStateException("文档解析失败：" + fileName, e);
            }
        } else if (IMAGE_EXTENSIONS.contains(extension)) {
            String text;
            try {
                text = imageTextExtractor.extractText(filePath);
            } catch (RuntimeException e) {
                throw new IllegalStateException("图片文字提取失败：" + fileName, e);
            }
            document = Document.from(text);
        } else {
            String type = extension.isEmpty() ? "无扩展名" : extension;
            throw new IllegalArgumentException("不支持的文档类型：" + type
                    + "，仅支持 .md/.txt/.pdf/.doc/.docx/.xls/.xlsx/.ppt/.pptx/.png/.jpg/.jpeg/.bmp/.webp");
        }

        // 解析结果为空时直接拒绝，避免把空文档灌进向量库污染检索
        if (document.text() == null || document.text().isBlank()) {
            throw new IllegalArgumentException("文档内容为空，无法入库：" + fileName);
        }

        // 所有文档都先带来源文件名，供回答时注明出处和按来源检索
        Metadata metadata = document.metadata().copy()
                .put("source", fileName);
        String baseName = baseNameOf(fileName);

        // 医生档案放在 knowledge/doctor 目录：命中医生登记簿时补医生身份元数据，供医生链路按 doctor_id 过滤
        // doc_type=doctor_profile 用来区分普通科室文档和医生档案，避免检索医生信息时把科室介绍也混进来
        DoctorRegistry.Doctor doctor = findDoctor(path, baseName);
        if (doctor != null) {
            metadata.put("doc_type", "doctor_profile"); // 检索时固定按这个类型过滤
            metadata.put("doctor_id", doctor.id()); // 如 D001，检索时按本轮医生范围过滤
            metadata.put("doctor_name", doctor.name()); // 如 张建国，拼进提示词方便模型区分医生
            metadata.put("department", doctor.department()); // 如 神经内科，回答和溯源时展示
        } else {
            // 普通科室文档：文件名以“科”结尾时提取科室，如 神经内科.md 提取出 神经内科
            String department = extractDepartment(baseName);
            if (department != null) {
                metadata.put("department", department);
            }
        }
        // 返回新的 Document 时带上 metadata，后续切分出的每个片段都会继承这些元数据
        return Document.from(document.text(), metadata);
    }

    /**
     * 从文件路径和文件名识别医生档案：只认 knowledge/doctor 目录下且命中医生登记簿的文件。
     * 例如 knowledge/doctor/张建国.md 会命中 DoctorRegistry 里的张建国；普通科室文档返回 null。
     */
    private DoctorRegistry.Doctor findDoctor(String path, String baseName) {
        // 统一把 Windows 反斜杠换成斜杠，避免路径格式不同导致目录判断失败
        String normalizedPath = path.replace('\\', '/');
        if (!normalizedPath.contains("/doctor/")) {
            return null;
        }
        return doctorRegistry.findByName(baseName);
    }

    /**
     * 从文件名提取科室：约定科室文档命名为「XX科.扩展名」，其余文档（医院信息、科室信息）无科室归属，返回 null。
     */
    private String extractDepartment(String baseName) {
        if (baseName.endsWith("科")) {
            return baseName;
        }
        return null;
    }

    /**
     * 去掉文件扩展名，返回文件名主体。
     */
    private String baseNameOf(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    /**
     * 取文件名的小写扩展名（含点），无扩展名时返回空串。
     */
    private String extensionOf(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(dotIndex).toLowerCase(Locale.ROOT) : "";
    }
}
