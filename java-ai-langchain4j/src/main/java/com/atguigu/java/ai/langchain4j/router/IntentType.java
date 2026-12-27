package com.atguigu.java.ai.langchain4j.router;

/**
 * 意图分类结果：IntentRouter 判断这句话该交给谁处理，ChatService 按它分派到对应的子 Agent。
 * 这里的每个枚举值都对应 ChatService 里 switch 的一个分支，新增意图时要同步加分支。
 */
public enum IntentType {

    MEDICAL_CONSULT, // 医学咨询：症状、疾病、用药、治疗方案、推荐科室等
    APPOINTMENT,     // 预约挂号：查号源、预约、取消、改约
    DOCTOR_INFO,     // 医生信息咨询：专家门诊挂号费、出诊时间、擅长、科室等
    OTHER            // 其他：打招呼、闲聊、与医疗无关的领域（兜底分类）
}