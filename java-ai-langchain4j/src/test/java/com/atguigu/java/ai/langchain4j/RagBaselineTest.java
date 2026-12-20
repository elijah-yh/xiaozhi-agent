package com.atguigu.java.ai.langchain4j;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.rag.AugmentationRequest;
import dev.langchain4j.rag.AugmentationResult;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Metadata;
import dev.langchain4j.rag.query.Query;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.function.Function;

/**
 * RAG 检索评测：对同一套用例分别跑「初筛（只检索）」和「完整管线（检索 + 重排）」两路，
 * 统计 Hit@1 / Hit@3 / MRR / 无答案拒答率，用来对比重排前后的效果。
 */
@SpringBootTest
public class RagBaselineTest {

    @Autowired
    private ContentRetriever contentRetriever;

    @Autowired
    private RetrievalAugmentor retrievalAugmentor;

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
    public void evaluate() {
        System.out.println("========== RAG 评测 ==========");
        System.out.println("【初筛】只走检索器（重排前口径）");
        report(run(this::retrieveTexts));
        System.out.println("【完整管线】检索 + 重排（重排后口径）");
        report(run(this::augmentTexts));
    }

    /** 对每道题按给定方式取片段文本，统计四项指标 */
    private Metrics run(Function<String, List<String>> provider) {
        int total = 0;            // 有答案题数
        int hit1 = 0;             // Top1 命中数
        int hit3 = 0;             // Top3 命中数
        double mrrSum = 0;        // 倒数排名之和，最后除总数得 MRR
        int noAnswerTotal = 0;    // 无答案题数
        int noAnswerRejected = 0; // 无答案题被拒答（检索为空）数

        for (EvalCase c : CASES) {
            List<String> texts = provider.apply(c.question());
            if (c.noAnswer()) {
                noAnswerTotal++;
                if (texts.isEmpty()) {
                    noAnswerRejected++;
                }
                continue;
            }
            total++;
            int rank = 0; // 期望关键词第一次出现的排名（从 1 起），0 表示没命中
            for (int i = 0; i < texts.size(); i++) {
                if (texts.get(i).contains(c.expectKeyword())) {
                    rank = i + 1;
                    break;
                }
            }
            if (rank == 1) hit1++;
            if (rank >= 1 && rank <= 3) hit3++;
            if (rank > 0) mrrSum += 1.0 / rank;
        }
        return new Metrics(total, hit1, hit3, mrrSum, noAnswerTotal, noAnswerRejected);
    }

    private void report(Metrics m) {
        System.out.printf("Hit@1 = %d / %d%n", m.hit1(), m.total());
        System.out.printf("Hit@3 = %d / %d%n", m.hit3(), m.total());
        System.out.printf("MRR = %.3f%n", m.total() == 0 ? 0 : m.mrrSum() / m.total());
        System.out.printf("无答案拒答率 = %d / %d%n", m.noAnswerRejected(), m.noAnswerTotal());
    }

    /** 初筛：只走检索器，返回片段文本 */
    private List<String> retrieveTexts(String question) {
        return contentRetriever.retrieve(Query.from(question)).stream()
                .map(content -> content.textSegment().text())
                .toList();
    }

    /** 完整管线：检索 + 重排，返回最终注入模型的片段文本 */
    private List<String> augmentTexts(String question) {
        UserMessage userMessage = UserMessage.from(question);
        AugmentationRequest request = new AugmentationRequest(userMessage, Metadata.from(userMessage, null, null));
        AugmentationResult result = retrievalAugmentor.augment(request);
        return result.contents().stream()
                .map(content -> content.textSegment().text())
                .toList();
    }

    /** 指标汇总 */
    record Metrics(int total, int hit1, int hit3, double mrrSum, int noAnswerTotal, int noAnswerRejected) {}
}
