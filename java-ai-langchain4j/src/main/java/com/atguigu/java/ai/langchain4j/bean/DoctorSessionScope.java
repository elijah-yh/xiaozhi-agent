package com.atguigu.java.ai.langchain4j.bean;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

/**
 * 医生咨询的会话范围：按 memoryId 保存上一轮确定的医生 ID 列表，用于多轮范围继承。
 * 为什么单独存一份：聊天记忆会被摘要压缩或裁剪，而检索器做 doctor_id 过滤时只拿得到 memoryId，
 * 所以把医生范围单独放在 doctor_session_scope 集合，保证多轮检索时范围不丢。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Document("doctor_session_scope")
public class DoctorSessionScope {

    // 与聊天会话共用同一个 memoryId
    @Id
    private Long memoryId;

    // 当前会话确定的医生范围，按 DoctorRegistry 中的医生 ID 保存
    private List<String> doctorIds;
}
