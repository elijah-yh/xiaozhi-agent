package com.atguigu.java.ai.langchain4j;

import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * RAG 检索评测基线：改造（B1~B4）前先跑一次，记录当前 Hit@1，作为前后对比的基准数字。
 */
@SpringBootTest
public class RagBaselineTest {

    @Autowired
    private ContentRetriever contentRetriever;

    /** 评测用例：问题 + 期望命中片段的核心词 + 是否无答案题 */
    record EvalCase(String question, String expectKeyword, boolean noAnswer) {}

    /** 评测集：4 条有答案题 + 1 条无答案题 */
    private static final List<EvalCase> CASES = List.of(
            new EvalCase("神经内科主要诊治哪些疾病？", "睡眠障碍", false),
            new EvalCase("北京协和医院东单院区地址在哪？", "帅府园", false),
            new EvalCase("神经内科张医生擅长什么？", "脑血管病", false),
            new EvalCase("协和医院下午门诊几点开始？", "13:30", false),
            new EvalCase("北京协和医院能做近视激光手术吗？", null, true)
    );

    @Test
    public void baseline() {
        int hit = 0;
        System.out.println("========== RAG 基线评测（改造前） ==========");
        for (EvalCase evalCase : CASES) {
            List<Content> contents = contentRetriever.retrieve(Query.from(evalCase.question()));
            boolean isHit;
            if (evalCase.noAnswer()) {
                // 无答案题：检索不到内容才算对（拒答）
                isHit = contents.isEmpty();
            } else {
                // 有答案题：命中的片段文本里包含期望关键词
                isHit = contents.stream()
                        .anyMatch(content -> content.textSegment().text().contains(evalCase.expectKeyword()));
            }
            if (isHit) {
                hit++;
            }
            System.out.printf("[%s] %s%n", isHit ? "命中" : "未命中", evalCase.question());
            for (Content content : contents) {
                System.out.printf("    检索到片段：%s%n", content.textSegment().text());
            }
        }
        System.out.printf("========== Hit@1 = %d / %d ==========%n", hit, CASES.size());
    }
}
