package com.atguigu.java.ai.langchain4j.router;

/**
 * 意图分类结果：IntentRouter 判断这句话该交给谁处理，C3 编排时按它分派到对应的子 Agent。
 */
public enum IntentType {

    MEDICAL_CONSULT, // 医学咨询：症状、疾病、用药、治疗方案、推荐科室等
    APPOINTMENT,     // 预约挂号：查号源、预约、取消、改约
    OTHER            // 其他：打招呼、闲聊、与医疗无关的领域（兜底分类）
}