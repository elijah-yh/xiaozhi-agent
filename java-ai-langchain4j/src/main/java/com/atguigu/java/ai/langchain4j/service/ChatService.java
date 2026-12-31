package com.atguigu.java.ai.langchain4j.service;

import com.atguigu.java.ai.langchain4j.assistant.AppointmentAgent;
import com.atguigu.java.ai.langchain4j.assistant.DoctorAgent;
import com.atguigu.java.ai.langchain4j.assistant.MedicalConsultAgent;
import com.atguigu.java.ai.langchain4j.assistant.XiaozhiAgent;
import com.atguigu.java.ai.langchain4j.guardrail.SafeInputGuardrail;
import com.atguigu.java.ai.langchain4j.router.IntentRouter;
import com.atguigu.java.ai.langchain4j.router.IntentType;
import com.atguigu.java.ai.langchain4j.store.MongoChatMemoryStore;
import dev.langchain4j.data.message.UserMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * 对话编排：先做输入护轨，再由意图路由分诊，最后把本轮输入分派给对应的 Agent。
 */
@Slf4j
@Service
public class ChatService {

    @Autowired
    private IntentRouter intentRouter;

    @Autowired
    private MedicalConsultAgent medicalConsultAgent;

    @Autowired
    private AppointmentAgent appointmentAgent;

    @Autowired
    private XiaozhiAgent xiaozhiAgent;

    @Autowired
    private DoctorAgent doctorAgent;

    @Autowired
    private DoctorScopeService doctorScopeService;

    @Autowired
    private SafeInputGuardrail safeInputGuardrail;

    @Autowired
    private MongoChatMemoryStore mongoChatMemoryStore;

    /**
     * 接收一轮用户输入，先过输入护轨，再按意图分派给对应的 Agent，并把流式结果原样返回。
     */
    public Flux<String> chat(Long memoryId, String message) {
        // 1. 护轨：拦截敏感词和提示词注入，命中直接返回提示语，不再调用模型
        if (!safeInputGuardrail.validate(UserMessage.from(message)).isSuccess()) {
            log.warn("输入护轨拦截，memoryId={}", memoryId);
            return Flux.just(SafeInputGuardrail.BLOCKED_TIP);
        }

        // 2. 分类：判断本轮属于哪类意图；分类调用失败（超时、返回不在枚举内等）时按兜底意图处理，不让整轮对话挂掉
        IntentType intent;
        try {
            intent = intentRouter.classify(message);
        } catch (Exception e) {
            log.warn("意图分类失败，按 OTHER 兜底，memoryId={}", memoryId, e);
            intent = IntentType.OTHER;
        }
        log.info("意图路由：memoryId={}, intent={}", memoryId, intent);

        // 3. 分派：医学咨询走知识库，预约挂号走挂号工具，医生信息先确定医生范围再检索医生档案，其余交给全能力 Agent 兜底
        // 4. 透传：Flux 原样返回，用户看到的是边生成边推送的流式回答
        Flux<String> answer = switch (intent) {
            case MEDICAL_CONSULT -> medicalConsultAgent.chat(memoryId, message);
            case APPOINTMENT -> appointmentAgent.chat(memoryId, message);
            case DOCTOR_INFO -> {
                // 先确定本轮查询哪些医生
                DoctorScopeService.DoctorScopeResult scope = doctorScopeService.resolve(memoryId, message);
                // 没有医生范围时直接反问，不检索也不调模型
                if (scope.needClarify()) {
                    log.info("医生信息咨询缺少医生范围，直接反问，memoryId={}", memoryId);
                    yield Flux.just(scope.message());
                }
                // 有范围才进入医生 Agent；范围不通过参数传，由 DoctorAgentConfig.buildDoctorFilter 按 memoryId 反查 MongoDB 获取
                yield doctorAgent.chat(memoryId, message);
            }
            default -> xiaozhiAgent.chat(memoryId, message);
        };
        // 模型生成异常时不断流，兜底返回友好提示
        return answer.onErrorResume(e -> {
            log.error("模型生成异常，返回兜底提示，memoryId={}", memoryId, e);
            return Flux.just("当前服务繁忙，请稍后重试");
        });
    }

    /**
     * 清理会话：删除聊天记忆和医生范围，避免新建会话继承旧范围。
     */
    public void clearMemory(Long memoryId) {
        mongoChatMemoryStore.deleteMessages(memoryId);
        doctorScopeService.clear(memoryId);
    }
}
