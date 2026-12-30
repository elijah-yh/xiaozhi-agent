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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * RAG 分层评测：30 条用例按题型分层（直接事实 / 口语改写 / 跨段 / 科室混淆 / 无答案），
 * 同一套用例分别跑「初筛（只检索）」和「完整管线（检索 + 重排）」两路，
 * 按题型统计 Hit@1 / Hit@3 / MRR 与拦截、过滤通过数，用来判断重排值不值得保留。
 */
@SpringBootTest
public class RagBaselineTest {

    @Autowired
    @Qualifier("contentRetrieverXiaozhiPincone")
    private ContentRetriever contentRetriever;

    @Autowired
    @Qualifier("retrievalAugmentorXiaozhi")
    private RetrievalAugmentor retrievalAugmentor;

    /** 题型：决定该用哪种判据计算，前三种算命中排名，后两种算拦截是否成功 */
    enum CaseType {
        FACT("直接事实"),
        PARAPHRASE("口语改写"),
        MULTI("跨段"),
        CONFUSION("科室混淆"),
        NO_ANSWER("无答案");

        private final String label;

        CaseType(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    /**
     * 评测用例：对 FACT / PARAPHRASE / MULTI 来说 keywords 是期望关键词（MULTI 多个，要求全部出现在前 3）；
     * 对 CONFUSION 来说 keywords 是禁用关键词，出现就说明过滤没挡住其他科室；NO_ANSWER 的 keywords 为空。
     */
    record EvalCase(CaseType type, String question, List<String> keywords) {}

    /** 30 条用例：10 直接事实 + 8 口语改写 + 5 跨段 + 2 科室混淆 + 5 无答案，出处覆盖 11 份知识文档 */
    private static final List<EvalCase> CASES = List.of(
            // 直接事实：问法贴着文档原文，验证基本召回
            new EvalCase(CaseType.FACT, "北院地址在哪？", List.of("海宁路")),
            new EvalCase(CaseType.FACT, "下午门诊几点开始？", List.of("13:30")),
            new EvalCase(CaseType.FACT, "急诊是几点到几点？", List.of("24 小时")),
            new EvalCase(CaseType.FACT, "预约挂号需要提供哪些信息？", List.of("身份证号")),
            new EvalCase(CaseType.FACT, "神经内科主要诊治哪些疾病？", List.of("睡眠障碍")),
            new EvalCase(CaseType.FACT, "心内科主要诊治哪些疾病？", List.of("冠心病")),
            new EvalCase(CaseType.FACT, "呼吸内科主要诊治哪些疾病？", List.of("慢阻肺")),
            new EvalCase(CaseType.FACT, "消化内科能做什么检查？", List.of("胃镜")),
            new EvalCase(CaseType.FACT, "眼科吴德明医生擅长什么？", List.of("白内障")),
            new EvalCase(CaseType.FACT, "妇产科孙丽华医生擅长什么？", List.of("高危妊娠")),

            // 口语改写：同一批事实片段换日常说法，验证 embedding 对问法变化的泛化
            new EvalCase(CaseType.PARAPHRASE, "你们北院在哪儿啊？", List.of("海宁路")),
            new EvalCase(CaseType.PARAPHRASE, "下午几点开始看病？", List.of("13:30")),
            new EvalCase(CaseType.PARAPHRASE, "半夜去医院有人接诊吗？", List.of("24 小时")),
            new EvalCase(CaseType.PARAPHRASE, "挂号得带啥证件？", List.of("身份证号")),
            new EvalCase(CaseType.PARAPHRASE, "神经内科都看些什么毛病？", List.of("睡眠障碍")),
            new EvalCase(CaseType.PARAPHRASE, "心内科是治啥病的？", List.of("冠心病")),
            new EvalCase(CaseType.PARAPHRASE, "呼吸内科管哪些病？", List.of("慢阻肺")),
            new EvalCase(CaseType.PARAPHRASE, "眼科哪个大夫看白内障？", List.of("白内障")),

            // 跨段：答案分散在医生文档和医院信息两处，不能带科室名（带科室名会被 metadata 过滤成单科室检索），验证 Top3 能否把两段都取回
            new EvalCase(CaseType.MULTI, "张建国医生周二下午几点开始出诊？", List.of("张建国", "13:30")),
            new EvalCase(CaseType.MULTI, "周敏医生在北院还是南院出诊？", List.of("周敏", "南院")),
            new EvalCase(CaseType.MULTI, "吴德明医生在北院有门诊吗？", List.of("吴德明", "南院")),
            new EvalCase(CaseType.MULTI, "杨海涛医生是在北院出诊吗？", List.of("杨海涛", "北院")),
            new EvalCase(CaseType.MULTI, "陈国栋医生出诊的院区能做胃镜吗？", List.of("陈国栋", "北院", "胃镜")),

            // 科室混淆：问题里点的是甲科室，答案在乙科室，验证 metadata 过滤能把乙科室片段挡住
            new EvalCase(CaseType.CONFUSION, "心内科张建国医生擅长什么？", List.of("脑血管病")),
            new EvalCase(CaseType.CONFUSION, "妇产科李慧敏医生擅长什么？", List.of("癫痫")),

            // 无答案：语料里确实没有这些信息，验证检索为空时能拦下来不硬答
            new EvalCase(CaseType.NO_ANSWER, "医院停车场怎么收费？", List.of()),
            new EvalCase(CaseType.NO_ANSWER, "种一颗牙大概多少钱？", List.of()),
            new EvalCase(CaseType.NO_ANSWER, "医保报销比例是多少？", List.of()),
            new EvalCase(CaseType.NO_ANSWER, "体检套餐包含哪些项目？", List.of()),
            new EvalCase(CaseType.NO_ANSWER, "上海市第一人民医院能做近视激光手术吗？", List.of())
    );

    @Test
    public void evaluate() {
        System.out.println("========== RAG 分层评测（" + CASES.size() + " 题） ==========");
        Map<CaseType, Metrics> coarse = run(this::retrieveTexts);
        Map<CaseType, Metrics> full = run(this::augmentTexts);
        report("初筛（只检索，不重排）", coarse);
        report("完整管线（检索 + 重排 Top3）", full);
        compare(coarse, full);
    }

    /** 单个题型的统计：命中类题型记 Hit@1 / Hit@3 / MRR，拦截类题型记通过数 */
    static class Metrics {
        int total;
        int hit1;
        int hit3;
        double mrrSum;
        int guardPass;
    }

    /** 跑一遍全部用例：先按题型拿到对应统计对象，再按题型各自的判据累计 */
    private Map<CaseType, Metrics> run(Function<String, List<String>> provider) {
        Map<CaseType, Metrics> stats = new EnumMap<>(CaseType.class);
        for (CaseType type : CaseType.values()) {
            stats.put(type, new Metrics());
        }
        for (EvalCase c : CASES) {
            List<String> texts = provider.apply(c.question());
            Metrics m = stats.get(c.type());
            m.total++;
            switch (c.type()) {
                case NO_ANSWER -> {
                    // 无答案题：检索结果为空才算拦下
                    if (texts.isEmpty()) {
                        m.guardPass++;
                    }
                }
                case CONFUSION -> {
                    // 科室混淆题：禁用词一次都没出现，说明过滤生效
                    boolean leaked = texts.stream().anyMatch(text -> containsAny(text, c.keywords()));
                    if (!leaked) {
                        m.guardPass++;
                    }
                }
                default -> {
                    // 命中题：按最差关键词的名次算，跨段题要两段都进前 3 才算命中
                    int rank = worstRank(texts, c.keywords());
                    if (rank == 1) {
                        m.hit1++;
                    }
                    if (rank >= 1 && rank <= 3) {
                        m.hit3++;
                    }
                    if (rank > 0) {
                        m.mrrSum += 1.0 / rank;
                    }
                }
            }
        }
        return stats;
    }

    /** 逐个关键词找第一次出现的片段位置（从 1 起），取最大名次；任一关键词缺失记 0 表示没命中 */
    private int worstRank(List<String> texts, List<String> keywords) {
        int worst = 0;
        for (String keyword : keywords) {
            int rank = 0;
            for (int i = 0; i < texts.size(); i++) {
                if (texts.get(i).contains(keyword)) {
                    rank = i + 1;
                    break;
                }
            }
            if (rank == 0) {
                return 0;
            }
            worst = Math.max(worst, rank);
        }
        return worst;
    }

    /** 片段是否包含任意一个关键词 */
    private boolean containsAny(String text, List<String> keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    /** 按题型打一张表：命中类看 Hit@1 / Hit@3 / MRR，拦截类看通过数 */
    private void report(String title, Map<CaseType, Metrics> stats) {
        System.out.println("【" + title + "】");
        for (CaseType type : CaseType.values()) {
            Metrics m = stats.get(type);
            if (m.total == 0) {
                continue;
            }
            if (type == CaseType.NO_ANSWER || type == CaseType.CONFUSION) {
                System.out.printf("%s %d 题：通过 %d / %d%n", type.label(), m.total, m.guardPass, m.total);
            } else {
                System.out.printf("%s %d 题：Hit@1 = %d / %d，Hit@3 = %d / %d，MRR = %.3f%n",
                        type.label(), m.total, m.hit1, m.total, m.hit3, m.total, m.mrrSum / m.total);
            }
        }
        System.out.println();
    }

    /** 两路对比：同一题型下重排带来的变化，Hit@1 和 MRR 变大说明重排有增益 */
    private void compare(Map<CaseType, Metrics> coarse, Map<CaseType, Metrics> full) {
        System.out.println("【两路对比：完整管线 - 初筛】");
        for (CaseType type : CaseType.values()) {
            Metrics a = coarse.get(type);
            Metrics b = full.get(type);
            if (a.total == 0) {
                continue;
            }
            if (type == CaseType.NO_ANSWER || type == CaseType.CONFUSION) {
                System.out.printf("%s：通过数 %d → %d%n", type.label(), a.guardPass, b.guardPass);
            } else {
                System.out.printf("%s：Hit@1 %d → %d，MRR %.3f → %.3f%n",
                        type.label(), a.hit1, b.hit1, a.mrrSum / a.total, b.mrrSum / b.total);
            }
        }
    }

    /** 初筛：只走检索器，返回片段文本，并打印每题每块的 score 用于调阈值 */
    private List<String> retrieveTexts(String question) {
        // 查询向量检索器，拿到初筛片段
        List<Content> contents = contentRetriever.retrieve(Query.from(question));
        // 打印当前题返回块数量和每块的 score 分数（用于调阈值）
        System.out.println("问题: " + question + " -> 返回块数: " + contents.size());
        for (int i = 0; i < contents.size(); i++) {
            Content content = contents.get(i);
            Object score = content.metadata().get(ContentMetadata.SCORE);
            System.out.printf("   [%d] score=%s%n", i + 1, score);
        }
        // 把片段文本收集起来，供后面的命中判断使用
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < contents.size(); i++) {
            texts.add(contents.get(i).textSegment().text());
        }
        return texts;
    }

    /** 完整管线：检索 + 重排，返回最终注入模型的片段文本，并打印每题每块的 score */
    private List<String> augmentTexts(String question) {
        // 把问题组装成 UserMessage / AugmentationRequest，走完整管线（初筛 + 重排）
        UserMessage userMessage = UserMessage.from(question);
        AugmentationRequest request = new AugmentationRequest(userMessage, Metadata.from(userMessage, null, null));
        AugmentationResult result = retrievalAugmentor.augment(request);
        // 取出重排后的片段列表
        List<Content> contents = result.contents();
        // 打印当前题返回块数量和每块的重排分（用于调重排阈值）
        System.out.println("问题: " + question + " -> 返回块数: " + contents.size());
        for (int i = 0; i < contents.size(); i++) {
            Content content = contents.get(i);
            Object score = content.metadata().get(ContentMetadata.RERANKED_SCORE);
            System.out.printf("   [%d] rerankScore=%s%n", i + 1, score);
        }
        // 把片段文本收集起来，供后面的命中判断使用
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < contents.size(); i++) {
            texts.add(contents.get(i).textSegment().text());
        }
        return texts;
    }
}