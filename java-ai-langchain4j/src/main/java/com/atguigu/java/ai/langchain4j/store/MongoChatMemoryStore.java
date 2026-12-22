package com.atguigu.java.ai.langchain4j.store;

import com.atguigu.java.ai.langchain4j.bean.ChatMessages;
import com.atguigu.java.ai.langchain4j.memory.MessageRecord;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * 会话记忆的存储层：把聊天记录持久化到 MongoDB，供 SummarizingChatMemory 读写。
 * 这样 Agent 的记忆不随服务重启丢失，多个会话按 conversationId 隔离。
 * 存的是把 Message 列表序列化后的 JSON 字符串，读取时再反序列化回消息对象。
 */
@Component
public class MongoChatMemoryStore {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 读取某个会话的历史消息，Agent 每次对话前调用它把上下文带出来。
     */
    public List<Message> getMessages(String conversationId) {
        Criteria criteria = Criteria.where("memoryId").is(conversationId);
        Query query = new Query(criteria);
        ChatMessages chatMessages = mongoTemplate.findOne(query, ChatMessages.class);
        if (chatMessages == null) {
            // 没有记录时返回空列表而不是 null，避免 Agent 处理空指针
            return new LinkedList<>();
        }
        // 库里存的是 JSON 字符串，读出来要反序列化回消息对象
        return fromJson(chatMessages.getContent());
    }

    /**
     * 保存/更新某个会话的消息：Agent 每轮对话结束后调用它写回最新上下文。
     */
    public void updateMessages(String conversationId, List<Message> messages) {
        Criteria criteria = Criteria.where("memoryId").is(conversationId);
        Query query = new Query(criteria);
        Update update = new Update();
        // 消息列表先序列化成 JSON 再存
        update.set("content", toJson(messages));

        // upsert：按 conversationId 查得到就更新，查不到就新建
        mongoTemplate.upsert(query, update, ChatMessages.class);
    }

    /**
     * 删除某个会话的全部历史消息，对应前端的「新建对话/清空会话」。
     */
    public void deleteMessages(String conversationId) {
        Criteria criteria = Criteria.where("memoryId").is(conversationId);
        Query query = new Query(criteria);
        mongoTemplate.remove(query, ChatMessages.class);
    }

    private String toJson(List<Message> messages) {
        List<MessageRecord> records = new ArrayList<>();
        for (Message message : messages) {
            // 工具调用过程不落记忆：读回来无法还原调用 id，跳过
            if (message.getMessageType() == MessageType.TOOL) {
                continue;
            }
            records.add(new MessageRecord(message.getMessageType().name(), message.getText()));
        }
        try {
            return objectMapper.writeValueAsString(records);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("会话记忆序列化失败", e);
        }
    }

    private List<Message> fromJson(String content) {
        List<Message> messages = new LinkedList<>();
        if (content == null || content.isBlank()) {
            return messages;
        }
        try {
            for (MessageRecord record : objectMapper.readValue(content, new TypeReference<List<MessageRecord>>() {
            })) {
                messages.add(toMessage(record));
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("会话记忆反序列化失败", e);
        }
        return messages;
    }

    private Message toMessage(MessageRecord record) {
        return switch (MessageType.valueOf(record.type())) {
            case SYSTEM -> new SystemMessage(record.text());
            case USER -> new UserMessage(record.text());
            default -> new AssistantMessage(record.text());
        };
    }
}
