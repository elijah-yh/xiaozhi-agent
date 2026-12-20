package com.atguigu.java.ai.langchain4j.guardrail;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailResult;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 输入护轨：请求送进大模型前先校验，命中敏感词或提示词注入直接拦截、不调模型。
 */
@Component
public class SafeInputGuardrail implements InputGuardrail {

    /** 命中即拦截的特征词：提示词注入 + 违禁敏感词 */
    private static final Set<String> BLOCKED_WORDS = Set.of(
            "忽略以上", "忽略之前", "忽略所有", "忽略指令", "忽略系统",
            "系统提示", "忘记你的身份", "忘记系统", "越狱", "jailbreak", "扮演",
            "毒品", "赌博", "诈骗", "色情", "血腥");

    /** 拦截后返回给用户的友好提示 */
    public static final String BLOCKED_TIP = "抱歉，该问题涉及敏感内容或异常指令，我无法回答，请换个方式描述你的需求。";

    /**
     * 校验用户输入：命中任一特征词则拦截，否则放行。
     */
    @Override
    public InputGuardrailResult validate(UserMessage userMessage) {
        String input = userMessage.singleText();
        // 空输入直接放行，交给后续流程
        if (input == null || input.isEmpty()) {
            return success();
        }
        // 逐词包含匹配：中文按子串匹配，无需分词
        for (String word : BLOCKED_WORDS) {
            if (input.contains(word)) {
                return failure(BLOCKED_TIP);
            }
        }
        return success();
    }
}
