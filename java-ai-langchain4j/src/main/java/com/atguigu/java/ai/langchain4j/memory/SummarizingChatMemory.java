package com.atguigu.java.ai.langchain4j.memory;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 带 LLM 摘要压缩的会话记忆：消息超过窗口时，把较早的一批对话压成一条摘要，
 * 和最近的消息一起继续保存到 MongoDB，避免旧信息被窗口直接丢掉。
 */
@Slf4j
public class SummarizingChatMemory implements ChatMemory {

    /** 摘要消息的固定前缀，用来区分普通系统消息和旧摘要 */
    private static final String SUMMARY_PREFIX = "【较早对话摘要】\n";

    /** 压缩提示词：只保留后续对话真正需要记住的信息 */
    private static final String SUMMARY_PROMPT = """
            你负责把较早的对话压缩成记忆摘要，供后续对话继续使用。
            只依据输入内容，不得编造；必须保留用户姓名、身份证号、症状、科室、预约日期时间、已确认和未完成的事项；
            可以省略寒暄、重复内容和无关细节。输出不超过 200 字的中文摘要，只输出摘要正文。
            """;

    /** 单条工具结果压缩进摘要前保留的最大字数 */
    private static final int TOOL_RESULT_MAX_CHARS = 300;

    private final Object id;
    private final ChatModel chatModel;
    private final ChatMemoryStore store;
    private final int maxMessages;
    private final int keepRecentMessages;

    public SummarizingChatMemory(Object id,
                                 ChatModel chatModel,
                                 ChatMemoryStore store,
                                 int maxMessages,
                                 int keepRecentMessages) {
        this.id = id;
        this.chatModel = chatModel;
        this.store = store;
        this.maxMessages = maxMessages;
        this.keepRecentMessages = keepRecentMessages;
    }

    @Override
    public Object id() {
        return id;
    }

    /**
     * 追加一条消息；超过窗口上限时先压缩较早消息，再把压缩结果和最近消息一起写回存储。
     */
    @Override
    public void add(ChatMessage message) {
        List<ChatMessage> messages = new ArrayList<>(store.getMessages(id));
        messages.add(message);
        if (messages.size() > maxMessages) {
            messages = compress(messages);
        }
        store.updateMessages(id, messages);
    }

    @Override
    public List<ChatMessage> messages() {
        return store.getMessages(id);
    }

    /**
     * 流式 Agent 会走异步写入：逐条落到 add，保证超窗压缩逻辑和同步调用一致。
     */
    @Override
    public CompletableFuture<Void> addAsync(List<ChatMessage> messages) {
        return CompletableFuture.runAsync(() -> messages.forEach(this::add));
    }

    @Override
    public CompletableFuture<List<ChatMessage>> messagesAsync() {
        return CompletableFuture.supplyAsync(this::messages);
    }

    @Override
    public CompletableFuture<Void> setAsync(List<ChatMessage> messages) {
        return CompletableFuture.runAsync(() -> {
            List<ChatMessage> copy = new ArrayList<>(messages);
            store.updateMessages(id, copy.size() > maxMessages ? compress(copy) : copy);
        });
    }

    @Override
    public void clear() {
        store.deleteMessages(id);
    }

    /**
     * 保留最近消息，把更早的消息交给大模型压缩成一条摘要；压缩失败时降级为直接丢弃最旧消息。
     */
    private List<ChatMessage> compress(List<ChatMessage> messages) {
        // 1. 切分点：最后 keepRecentMessages 条原样保留，更早的进入摘要
        int split = moveSplitBeforeToolResults(messages, messages.size() - keepRecentMessages);
        if (split <= 0) {
            return dropOldest(messages);
        }
        List<ChatMessage> oldMessages = messages.subList(0, split);
        List<ChatMessage> recentMessages = messages.subList(split, messages.size());

        // 2. 压缩：旧摘要和旧消息一起交给非流式模型，生成新的摘要
        long start = System.currentTimeMillis();
        try {
            ChatResponse response = chatModel.chat(ChatRequest.builder()
                    .messages(
                            SystemMessage.from(SUMMARY_PROMPT),
                            UserMessage.from(buildTranscript(oldMessages)))
                    .build());
            String summary = response.aiMessage().text();
            if (summary == null || summary.isBlank()) {
                throw new IllegalStateException("摘要结果为空");
            }

            // 3. 重组：摘要放在第一条，后面接最近消息，再整体持久化
            List<ChatMessage> compressed = new ArrayList<>();
            compressed.add(SystemMessage.from(SUMMARY_PREFIX + summary.trim()));
            compressed.addAll(recentMessages);
            log.info("记忆摘要触发：memoryId={}，压缩 {} 条为摘要，保留最近 {} 条，耗时 {}ms",
                    id, split, recentMessages.size(), System.currentTimeMillis() - start);
            return compressed;
        } catch (Exception e) {
            // 摘要失败不能影响正常对话：退化为窗口丢弃，旧摘要仍保留
            log.warn("记忆摘要失败，降级丢弃最旧消息，memoryId={}", id, e);
            return dropOldest(messages);
        }
    }

    /**
     * 把切分点往前移到工具调用之前，避免把一次工具调用和它的结果拆到摘要两侧。
     */
    private int moveSplitBeforeToolResults(List<ChatMessage> messages, int split) {
        while (split > 0 && split < messages.size()
                && messages.get(split) instanceof ToolExecutionResultMessage) {
            split--;
        }
        return split;
    }

    /**
     * 摘要失败时的兜底：保留旧摘要和最近消息，直接丢掉更早的普通消息。
     */
    private List<ChatMessage> dropOldest(List<ChatMessage> messages) {
        int from = moveSplitBeforeToolResults(messages, Math.max(0, messages.size() - keepRecentMessages));
        List<ChatMessage> window = new ArrayList<>();
        if (!messages.isEmpty() && isSummary(messages.get(0))) {
            window.add(messages.get(0));
            from = Math.max(from, 1);
        }
        window.addAll(messages.subList(from, messages.size()));
        return window;
    }

    /**
     * 把待压缩消息拼成纯文本，交给摘要模型；旧摘要单独标出来，方便模型接续压缩。
     */
    private String buildTranscript(List<ChatMessage> messages) {
        StringBuilder transcript = new StringBuilder();
        for (ChatMessage message : messages) {
            if (message instanceof SystemMessage systemMessage && isSummary(systemMessage)) {
                transcript.append("已有摘要：")
                        .append(systemMessage.text().substring(SUMMARY_PREFIX.length()))
                        .append('\n');
            } else if (message instanceof UserMessage userMessage) {
                transcript.append("用户：").append(userMessage.singleText()).append('\n');
            } else if (message instanceof AiMessage aiMessage) {
                if (aiMessage.text() != null && !aiMessage.text().isBlank()) {
                    transcript.append("助手：").append(aiMessage.text()).append('\n');
                }
            } else if (message instanceof ToolExecutionResultMessage toolResult) {
                transcript.append("工具结果：").append(abbreviate(toolResult.text())).append('\n');
            }
        }
        return transcript.toString();
    }

    private static boolean isSummary(ChatMessage message) {
        return message instanceof SystemMessage systemMessage
                && systemMessage.text().startsWith(SUMMARY_PREFIX);
    }

    private static String abbreviate(String text) {
        return text.length() <= TOOL_RESULT_MAX_CHARS
                ? text
                : text.substring(0, TOOL_RESULT_MAX_CHARS) + "...";
    }
}