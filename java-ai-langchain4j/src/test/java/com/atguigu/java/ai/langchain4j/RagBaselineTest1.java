package com.atguigu.java.ai.langchain4j;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.rag.AugmentationRequest;
import dev.langchain4j.rag.AugmentationResult;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.ContentMetadata;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Metadata;
import dev.langchain4j.rag.query.Query;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * RAG 检索评测基线测试（第一版）：
 * 对同一批评测用例分别执行「初筛（仅向量检索）」和「完整管线（检索 + 重排）」，
 * 统计 Hit@1、Hit@3、MRR 和无答案拒答率，并打印每道题的相似度得分用于调优 minScore。
 */
@SpringBootTest
public class RagBaselineTest1 {

    /** 初筛检索器（如 Milvus + EmbeddingStoreContentRetriever），负责按阈值和候选数捞取片段 */
    @Autowired
    @Qualifier("contentRetrieverXiaozhiPincone")
    private ContentRetriever contentRetriever;

    /** 完整检索增强管线（包含初筛 + 重排 Reranker），负责精排并裁剪最终注入模型的片段 */
    @Autowired
    @Qualifier("retrievalAugmentorXiaozhi")
    private RetrievalAugmentor retrievalAugmentor;

    /**
     * 评测入口：依次跑通「初筛」和「完整管线」两路并输出对比指标。
     */
    @Test
    public void evaluate() {
        // 评测数据集：二维数组每行 [问题, 期望命中的关键词]；关键词为 null 表示无答案题（应被拦截/返回空）
        String[][] cases = {
                {"神经内科主要诊治哪些疾病？", "睡眠障碍"},
                {"北院地址在哪？", "海宁路"},
                {"神经内科张建国医生擅长什么？", "脑血管病"},
                {"下午门诊几点开始？", "13:30"},
                {"上海市第一人民医院能做近视激光手术吗？", null}
        };

        System.out.println("========== RAG 评测 ==========");
        // useRerank = false：仅走初筛检索器（重排前口径）
        evaluatePipeline("【初筛】只走检索器（重排前）", cases, false);
        // useRerank = true：走完整管线（重排后口径）——重排会调 rerank 模型，先注掉只测向量检索
        // evaluatePipeline("【完整管线】检索 + 重排（重排后）", cases, true);
    }

    /**
     * 通用评测方法：遍历用例拉取片段、打印得分明细、计算四项检索指标并打印报表。
     *
     * @param title     当前评测分支的打印标题
     * @param cases     评测用例数组（[问题, 期望关键词]）
     * @param useRerank 是否启用重排管线；false 表示只走初筛
     */
    private void evaluatePipeline(String title, String[][] cases, boolean useRerank) {
        int total = 0;            // 有答案题总数量
        int hit1 = 0;             // 期望关键词出现在第 1 位的题数（Hit@1）
        int hit3 = 0;             // 期望关键词出现在前 3 位的题数（Hit@3）
        double mrrSum = 0;        // 命中排名的倒数累加和（用于计算 MRR）
        int noAnswerTotal = 0;    // 无答案题总数量
        int noAnswerRejected = 0; // 无答案题成功返回空（被拒答/拦截）的题数

        System.out.println("\n" + title);

        for (String[] item : cases) {
            String question = item[0];      // 当前评测问题
            String expectKeyword = item[1]; // 期望命中的关键词（null 代表无答案题）

            // 按开关组装请求并查出当前题的片段列表（初筛或重排后）
            List<Content> contents = loadContents(question, useRerank);

            // 打印当前题返回的块数量和每块的 SCORE 分数（用于反推 minScore）
            System.out.println("问题: " + question + " (期望: " + (expectKeyword == null ? "无答案" : expectKeyword) + ") -> 返回块数: " + contents.size());
            for (int i = 0; i < contents.size(); i++) {
                Content content = contents.get(i);
                Object score = content.metadata().get(ContentMetadata.SCORE);
                String text = content.textSegment().text();
                boolean hit = expectKeyword != null && text.contains(expectKeyword);
                System.out.printf("   [%d] score=%s, 命中期望=%s%n", i + 1, score, hit);
            }

            // 1. 无答案题分支：检索结果为空才算成功拦截，避免把无关片段喂给大模型引发幻觉
            if (expectKeyword == null) {
                noAnswerTotal++;
                if (contents.isEmpty()) {
                    noAnswerRejected++;
                }
                continue;
            }

            // 2. 有答案题分支：遍历返回片段，记录期望关键词首次出现的排名（1-based）
            total++;
            int rank = 0; // 0 表示未命中，1 表示第 1 名，依此类推
            for (int i = 0; i < contents.size(); i++) {
                String text = contents.get(i).textSegment().text(); // 提取当前片段纯文本
                if (text.contains(expectKeyword)) {
                    rank = i + 1;
                    break; // 只取首次命中的位置计算排名与倒数
                }
            }

            if (rank == 1) hit1++;                  // 命中 Top1
            if (rank >= 1 && rank <= 3) hit3++;     // 命中 Top3（召回安全垫）
            if (rank > 0) mrrSum += 1.0 / rank;     // 累加倒数排名分值
        }

        // 输出当前管线的汇总指标
        System.out.println("--- 汇总 ---");
        System.out.printf("Hit@1 = %d / %d%n", hit1, total);
        System.out.printf("Hit@3 = %d / %d%n", hit3, total);
        // 有答案题为 0 时防除零，MRR 保留 3 位小数
        System.out.printf("MRR = %.3f%n", total == 0 ? 0 : mrrSum / total);
        System.out.printf("无答案拒答率 = %d / %d%n", noAnswerRejected, noAnswerTotal);
    }

    /**
     * 按开关组装请求并查出结果，返回最终片段列表：
     * - useRerank = false：不组装增强请求，直接查初筛检索器，返回初筛后的片段列表（如 Top5）。
     * - useRerank = true：把问题组装成 UserMessage / AugmentationRequest，查完整管线（初筛 + 重排），返回精排裁剪后的片段列表（如 Top3）。
     *
     * @param question  用户提问文本
     * @param useRerank true 走 retrievalAugmentor（含重排），false 走 contentRetriever（仅初筛）
     * @return 检索到的片段列表
     */
    private List<Content> loadContents(String question, boolean useRerank) {
        // 仅初筛：直接查向量检索器，拿候选片段
        if (!useRerank) {
            return contentRetriever.retrieve(Query.from(question));
        }

        // 完整管线：组装请求对象 -> 查检索+重排管线 -> 返回精排后的片段
        UserMessage userMessage = UserMessage.from(question);
        AugmentationRequest request = new AugmentationRequest(userMessage, Metadata.from(userMessage, null, null));
        AugmentationResult result = retrievalAugmentor.augment(request);
        return result.contents();
    }
}