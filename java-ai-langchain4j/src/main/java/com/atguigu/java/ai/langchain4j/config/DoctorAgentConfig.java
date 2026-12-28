package com.atguigu.java.ai.langchain4j.config;

import com.atguigu.java.ai.langchain4j.service.DoctorScopeService;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.scoring.ScoringModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.aggregator.ReRankingContentAggregator;
import dev.langchain4j.rag.content.injector.DefaultContentInjector;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 医生信息咨询的 RAG 配置：单独建 retrievalAugmentorDoctor 和 contentRetrieverDoctor，
 * 只给 DoctorAgent 用；原医学咨询的 contentRetrieverXiaozhiPincone 不参与医生链路。
 */
@Configuration
public class DoctorAgentConfig {

    @Autowired
    private EmbeddingStore<TextSegment> embeddingStore;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Autowired
    private DoctorScopeService doctorScopeService;

    /**
     * 医生专用检索器：和原 contentRetrieverXiaozhiPincone 分开，只查医生档案，并按本轮医生范围过滤。
     */
    @Bean
    ContentRetriever contentRetrieverDoctor() {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingModel(embeddingModel) // 和普通知识库共用向量模型
                .embeddingStore(embeddingStore) // 和普通知识库共用向量库
                .maxResults(15) // 五位医生可能各自命中多个字段片段
                .minScore(0.6) // 过滤低相似度片段
                .dynamicFilter(this::buildDoctorFilter) // 按医生范围过滤
                .build();
    }

    /**
     * 医生专用 RAG 管线：独立于 retrievalAugmentorXiaozhi，检索 → 重排 → 注入来源和医生信息。
     */
    @Bean
    RetrievalAugmentor retrievalAugmentorDoctor(
            @Qualifier("contentRetrieverDoctor") ContentRetriever contentRetrieverDoctor,
            ScoringModel scoringModel) {
        return DefaultRetrievalAugmentor.builder()
                // 先用医生检索器初筛
                .contentRetriever(contentRetrieverDoctor)
                // 再重排，避免挂号费片段被其他字段挤掉
                .contentAggregator(ReRankingContentAggregator.builder()
                        .scoringModel(scoringModel)
                        .maxResults(15) // 五位医生多字段查询时避免漏人
                        .build())
                // 把来源、医生姓名、科室带进提示词
                .contentInjector(DefaultContentInjector.builder()
                        .metadataKeysToInclude(List.of("source", "doctor_name", "department"))
                        .build())
                .build();
    }

    /**
     * 给向量检索加过滤条件：只看医生档案，并且只查本轮医生。
     */
    private Filter buildDoctorFilter(Query query) {
        // 只查医生档案，排除科室、医院介绍
        Filter doctorProfileFilter = MetadataFilterBuilder.metadataKey("doc_type")
                .isEqualTo("doctor_profile");

        // 检索器只拿得到 memoryId，需要反查本轮医生范围
        Object memoryId = query.metadata() == null ? null : query.metadata().chatMemoryId();
        // 没有 memoryId 时无法反查范围，退化为只按 doc_type 过滤（会查到全部医生档案）
        if (memoryId == null) {
            return doctorProfileFilter;
        }
        List<String> doctorIds = doctorScopeService.getDoctorIds(Long.valueOf(memoryId.toString()));
        if (doctorIds.isEmpty()) {
            // 正常流程下无范围会先在 ChatService 反问，这里兜底同样退化为全部医生档案
            return doctorProfileFilter;
        }
        // 再限定本轮医生
        return Filter.and(
                doctorProfileFilter,
                MetadataFilterBuilder.metadataKey("doctor_id").isIn(doctorIds));
    }
}
