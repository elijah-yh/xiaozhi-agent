package com.atguigu.java.ai.langchain4j.rag;

import com.alibaba.cloud.ai.document.DocumentWithScore;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import com.atguigu.java.ai.langchain4j.config.RagConfig;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.List;

/**
 * RAG 检索管线：检索（初筛 5 条）→ 重排（rerank 重新打分取 Top 3）→ 拼成来源上下文，交给 Agent 回答。
 */
public class RagService {

    /** 初筛最多取 5 条最相关的知识片段，给模型更足上下文，也为评测算 Hit@3/MRR 铺路 */
    private static final int MAX_RESULTS = 5;

    private final VectorStore vectorStore;

    private final DepartmentExtractor departmentExtractor;

    private final RerankModel rerankModel;

    public RagService(VectorStore vectorStore,
                      DepartmentExtractor departmentExtractor,
                      RerankModel rerankModel) {
        this.vectorStore = vectorStore;
        this.departmentExtractor = departmentExtractor;
        this.rerankModel = rerankModel;
    }

    /**
     * 第一步：初筛，问题和文档都转成向量，按余弦相似度取最像的 5 条；
     * 先从问题里抠出科室，命中就只在该科室片段里检索，抠不出则全库检索。
     */
    public List<Document> retrieve(String question) {
        SearchRequest.Builder searchRequest = SearchRequest.builder()
                .query(question)
                .topK(MAX_RESULTS)
                // 相似度低于阈值的片段丢掉；Milvus 余弦分数原生是 cos，0.2 相当于 cos ≥ 0.2
                .similarityThreshold(RagConfig.SIMILARITY_THRESHOLD);
        Filter.Expression departmentFilter = departmentExtractor.departmentFilter(question);
        if (departmentFilter != null) {
            searchRequest.filterExpression(departmentFilter);
        }
        return vectorStore.similaritySearch(searchRequest.build());
    }

    /**
     * 第二步：重排，初筛结果交给 rerank 模型重新打分排序，取相关性最高的 3 条（条数由 yml 里的 top-n 控制）。
     */
    public List<Document> rerank(String question, List<Document> documents) {
        if (documents.isEmpty()) {
            return documents;
        }
        RerankResponse response = rerankModel.call(new RerankRequest(question, documents));
        return response.getResults().stream()
                .map(DocumentWithScore::getOutput)
                .toList();
    }

    /**
     * 拼给 Agent 的提问：有检索结果就带上参考资料（含来源和科室，模型才能注明出处），没有就原样返回问题。
     */
    public String augment(String question) {
        List<Document> documents = rerank(question, retrieve(question));
        if (documents.isEmpty()) {
            return question;
        }
        StringBuilder prompt = new StringBuilder("参考资料：\n");
        for (Document document : documents) {
            prompt.append('【')
                    // 灌库时已写进每个片段的元数据：来源文件名和所属科室；片段里没有的键自动跳过
                    .append("来源：").append(document.getMetadata().get("source"));
            Object department = document.getMetadata().get("department");
            if (department != null) {
                prompt.append("｜科室：").append(department);
            }
            prompt.append("】\n")
                    .append(document.getText())
                    .append('\n');
        }
        return prompt.append("\n用户问题：").append(question).toString();
    }
}
