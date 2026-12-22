package com.atguigu.java.ai.langchain4j.router;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

/**
 * 意图路由（多智能体的「分诊台」）：只做分类，不挂检索、不挂工具，
 * 判断用户这句话属于哪类，C3 编排据此把它分派给对应的子 Agent。
 */
@Component
public class IntentRouter {

    private static final String SYSTEM_PROMPT = """
            你是意图分类器，判断用户这句话属于哪一类，只输出分类结果，不要解释。
            MEDICAL_CONSULT：医学咨询，包括症状、疾病、用药、治疗方案、就医建议、推荐科室。
            APPOINTMENT：预约挂号，包括查询号源、预约挂号、取消挂号、修改预约。
            OTHER：其他，包括打招呼、闲聊、与医疗无关的领域。
            拿不准时归为 OTHER。
            """;

    private final ChatClient chatClient;

    public IntentRouter(ChatModel chatModel) {
        // 只要一次非流式的快速分类，用裸 ChatClient，不挂记忆、工具和检索
        this.chatClient = ChatClient.create(chatModel);
    }

    /**
     * 分类用户输入，返回三种意图之一（entity 把枚举当结构化输出，模型只能三选一）。
     */
    public IntentType classify(String message) {
        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(message)
                .call()
                .entity(IntentType.class);
    }
}