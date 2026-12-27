package com.atguigu.java.ai.langchain4j.router;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

/**
 * 意图路由（多智能体的「分诊台」）：只做分类，不挂检索、不挂工具，
 * 判断用户这句话属于哪类，C3 编排据此把它分派给对应的子 Agent。
 */
@AiService(
        wiringMode = EXPLICIT,
        chatModel = "qwenChatModel" // 只要一次非流式的快速分类，不挂流式模型
)
public interface IntentRouter {

    /**
     * 分类用户输入，返回意图枚举之一（LangChain4j 把枚举当结构化输出，模型只能从枚举里选）。
     */
    @SystemMessage("""
            你是意图分类器，判断用户这句话属于哪一类，只输出分类结果，不要解释。
            MEDICAL_CONSULT：医学咨询，包括症状、疾病、用药、治疗方案、就医建议、推荐科室。
            APPOINTMENT：预约挂号，包括查询号源、预约挂号、取消挂号、修改预约。
            DOCTOR_INFO：医生信息咨询，包括询问某位或多位医生的专家门诊挂号费、出诊时间、擅长领域、职称、所属科室。
            OTHER：其他，包括打招呼、闲聊、与医疗无关的领域。
            用户提到医生姓名（如张建国、王振华、刘志强、陈国栋、杨海涛）并询问或追问其信息时，归为 DOCTOR_INFO；
            用户要求办理挂号动作或查询号源时，归为 APPOINTMENT。
            拿不准时归为 OTHER。
            """)
    IntentType classify(@UserMessage String message);
}