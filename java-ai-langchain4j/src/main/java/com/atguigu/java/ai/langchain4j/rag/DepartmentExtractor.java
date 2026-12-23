package com.atguigu.java.ai.langchain4j.rag;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 科室提取器：检索前从用户问题里识别科室，转成向量库的元数据过滤条件；
 * 识别不出科室则返回 null，表示不过滤、走全库检索。
 */
@Component
public class DepartmentExtractor {

    // 知识库固定的 9 个科室名（与科室文档名一致）
    private static final List<String> DEPARTMENTS = List.of(
            "神经内科", "心内科", "呼吸内科", "消化内科", "骨科", "儿科", "眼科", "皮肤科", "妇产科");

    @Autowired
    private ChatModel chatModel;

    /**
     * 把用户问题转成科室过滤条件：命中科室就只在该科室片段里检索，识别不出返回 null 走全库。
     */
    public Filter departmentFilter(String question) {
        // 调大模型抠科室名
        // String department = extract(question);
        // 改用固定科室名单匹配：问题里出现哪个科室名就按哪个过滤
        String department = null;
        for (String dept : DEPARTMENTS) {
            if (question.contains(dept)) {
                department = dept;
                break;
            }
        }
        if (department == null || department.isEmpty()) {
            return null;
        }
        // 命中科室：按 department 元数据过滤，只检索该科室的片段
        return MetadataFilterBuilder.metadataKey("department").isEqualTo(department);
    }

    /**
     * 调大模型从问题里抠科室名，抠不出返回 null。
     */
    private String extract(String question) {
        ChatResponse response = chatModel.chat(ChatRequest.builder()
                .messages(new UserMessage("从这句话里提取科室名称，只回答科室名，没有科室就回答\"无\"：" + question))
                .build());
        String answer = response.aiMessage().text().trim();
        if (answer.isEmpty() || "无".equals(answer) || "没有".equals(answer)) {
            return null;
        }
        return answer;
    }
}
