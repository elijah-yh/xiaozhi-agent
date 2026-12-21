package com.atguigu.java.ai.langchain4j;

import com.atguigu.java.ai.langchain4j.assistant.XiaozhiAgent;
import com.atguigu.java.ai.langchain4j.service.ChatService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 多智能体拆分前后对比：同一组问题分别走「拆分前」全挂 Agent 和「拆分后」ChatService 编排，
 * 记录首字耗时、总耗时和回答原文，用于 C4 拆分前后对比（误调用 / 空检索 / 延迟）。
 */
@SpringBootTest
public class MultiAgentCompareTest {

    @Autowired
    private XiaozhiAgent xiaozhiAgent;

    @Autowired
    private ChatService chatService;

    /** 对比用例：标签 + 问题 */
    record Case(String label, String question) {}

    /** 三条问题分别对应：工具误调用/流程串台、空检索、兜底一致性 */
    private static final List<Case> CASES = List.of(
            new Case("医学咨询", "我最近总头痛，该吃什么药"),
            new Case("预约挂号", "帮我约2026-12-24上午心内科的号，我叫张三，身份证110101199001011234"),
            new Case("闲聊兜底", "你好，你是谁")
    );

    @Test
    public void compare() {
        System.out.println("========== 多智能体拆分前后对比 ==========");
        long memoryId = 1000;
        for (Case c : CASES) {
            // 每条路径用独立 memoryId，避免两路串记忆
            runAndPrint(c, "拆分前(全挂Agent)", xiaozhiAgent.chat(memoryId++, c.question()));
            runAndPrint(c, "拆分后(ChatService)", chatService.chat(memoryId++, c.question()));
        }
    }

    /** 跑一路对话：记录首字耗时、总耗时，打印路径和回答原文 */
    private void runAndPrint(Case c, String path, Flux<String> flux) {
        long start = System.currentTimeMillis();
        AtomicReference<Long> firstTokenMs = new AtomicReference<>();
        List<String> tokens = flux
                .doOnNext(t -> firstTokenMs.compareAndSet(null, System.currentTimeMillis() - start))
                .collectList()
                .block(Duration.ofMinutes(3));
        long totalMs = System.currentTimeMillis() - start;
        String answer = tokens == null ? "(无响应)" : String.join("", tokens);

        System.out.println("---------- [" + c.label() + "] " + path + " ----------");
        System.out.println("首字耗时=" + firstTokenMs.get() + "ms，总耗时=" + totalMs + "ms");
        System.out.println("回答：" + answer);
        System.out.println();
    }
}
