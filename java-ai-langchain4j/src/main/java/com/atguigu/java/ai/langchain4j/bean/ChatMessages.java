package com.atguigu.java.ai.langchain4j.bean;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document("chat_messages")
public class ChatMessages {

    // 唯一标识，映射到 MongoDB 文档的 _id 字段
    @Id
    private ObjectId id;

    // 修正：原文实体类写为 messageId，而持久化查询与数据库实际字段均为 memoryId
    private Object memoryId;

    private String content; // 存储当前聊天记录列表的json字符串
}
