package com.atguigu.java.ai.langchain4j.store;

import com.atguigu.java.ai.langchain4j.bean.ChatMessages;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.LinkedList;
import java.util.List;

/**
 * 会话记忆的存储层：实现 LangChain4j 的 ChatMemoryStore 接口，把聊天记录持久化到 MongoDB。
 * 这样 Agent 的记忆不随服务重启丢失，多个会话按 memoryId 隔离。
 * 存的是把 ChatMessage 列表序列化后的 JSON 字符串，读取时再反序列化回消息对象。
 */
@Component
public class MongoChatMemoryStore implements ChatMemoryStore {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 读取某个会话的历史消息，Agent 每次对话前调用它把上下文带出来。
     */
    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        Criteria criteria = Criteria.where("memoryId").is(memoryId);
        Query query = new Query(criteria);
        ChatMessages chatMessages = mongoTemplate.findOne(query, ChatMessages.class);
        if (chatMessages == null) {
            // 没有记录时返回空列表而不是 null，避免 Agent 处理空指针
            return new LinkedList<>();
        }
        // 库里存的是 JSON 字符串，读出来要反序列化回消息对象
        return ChatMessageDeserializer.messagesFromJson(chatMessages.getContent());
    }

    /**
     * 保存/更新某个会话的消息：Agent 每轮对话结束后调用它写回最新上下文。
     */
    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        Criteria criteria = Criteria.where("memoryId").is(memoryId);
        Query query = new Query(criteria);
        Update update = new Update();
        // 消息列表先序列化成 JSON 再存
        update.set("content", ChatMessageSerializer.messagesToJson(messages));

        // upsert：按 memoryId 查得到就更新，查不到就新建
        mongoTemplate.upsert(query, update, ChatMessages.class);
    }

    /**
     * 删除某个会话的全部历史消息，对应前端的「新建对话/清空会话」。
     */
    @Override
    public void deleteMessages(Object memoryId) {
        Criteria criteria = Criteria.where("memoryId").is(memoryId);
        Query query = new Query(criteria);
        mongoTemplate.remove(query, ChatMessages.class);
    }
}
