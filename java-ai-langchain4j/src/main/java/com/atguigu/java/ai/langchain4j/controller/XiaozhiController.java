package com.atguigu.java.ai.langchain4j.controller;

import com.atguigu.java.ai.langchain4j.assistant.AppointmentAgent;
import com.atguigu.java.ai.langchain4j.assistant.MedicalConsultAgent;
import com.atguigu.java.ai.langchain4j.assistant.XiaozhiAgent;
import com.atguigu.java.ai.langchain4j.bean.ChatForm;
import com.atguigu.java.ai.langchain4j.guardrail.SafeInputGuardrail;
import com.atguigu.java.ai.langchain4j.router.IntentRouter;
import com.atguigu.java.ai.langchain4j.store.MongoChatMemoryStore;
import dev.langchain4j.data.message.UserMessage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.Map;

@Tag(name = "硅谷小智")
@CrossOrigin
@RestController
@RequestMapping("/xiaozhi")
public class XiaozhiController {

    @Autowired
    private XiaozhiAgent xiaozhiAgent;

    @Autowired
    private MongoChatMemoryStore mongoChatMemoryStore;

    @Autowired
    private SafeInputGuardrail safeInputGuardrail;

    @Autowired
    private IntentRouter intentRouter;

    @Autowired
    private MedicalConsultAgent medicalConsultAgent;

    @Autowired
    private AppointmentAgent appointmentAgent;

    /**
     * 对话接口：前端把会话 ID 和问题发过来，这里直接转交给 Agent，并把流式结果原样返回。
     * Controller 只做转发，不做业务逻辑。
     */
    // produces = text/stream：告诉浏览器这是流式响应，边收边显示，不等全部生成完
    @Operation(summary = "对话")
    @PostMapping(value = "/chat", produces = "text/stream;charset=utf-8")
    public Flux<String> chat(@RequestBody ChatForm chatForm) {
        if (!safeInputGuardrail.validate(UserMessage.from(chatForm.getMessage())).isSuccess()) {
            return Flux.just(SafeInputGuardrail.BLOCKED_TIP);
        }
        // memoryId 决定用哪份记忆（前端本地保存，同一会话一直传同一个值）；message 是本轮问题
        return xiaozhiAgent.chat(chatForm.getMemoryId(), chatForm.getMessage());
    }

    @Operation(summary = "意图分类（演示）")
    @PostMapping("/intent")
    public Map<String, Object> intent(@RequestBody ChatForm chatForm) {
        return Map.of("message", chatForm.getMessage(),
                "intent", intentRouter.classify(chatForm.getMessage()));
    }

    @Operation(summary = "医学咨询（演示）")
    @PostMapping(value = "/consult", produces = "text/stream;charset=utf-8")
    public Flux<String> consult(@RequestBody ChatForm chatForm) {
        if (!safeInputGuardrail.validate(UserMessage.from(chatForm.getMessage())).isSuccess()) {
            return Flux.just(SafeInputGuardrail.BLOCKED_TIP);
        }
        return medicalConsultAgent.chat(chatForm.getMemoryId(), chatForm.getMessage());
    }

    @Operation(summary = "预约挂号（演示）")
    @PostMapping(value = "/appointment", produces = "text/stream;charset=utf-8")
    public Flux<String> appointment(@RequestBody ChatForm chatForm) {
        if (!safeInputGuardrail.validate(UserMessage.from(chatForm.getMessage())).isSuccess()) {
            return Flux.just(SafeInputGuardrail.BLOCKED_TIP);
        }
        return appointmentAgent.chat(chatForm.getMemoryId(), chatForm.getMessage());
    }

    @Operation(summary = "删除会话记忆")
    @DeleteMapping("/memory/{memoryId}")
    public String deleteMemory(@PathVariable("memoryId") Long memoryId) {
        mongoChatMemoryStore.deleteMessages(memoryId);
        return "删除成功";
    }
}
