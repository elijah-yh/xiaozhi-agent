package com.atguigu.java.ai.langchain4j.memory;

/**
 * 记忆里一条消息的持久化形态：只存类型和正文，读回时按类型还原成 Spring AI 的 Message。
 */
public record MessageRecord(String type, String text) {
}
