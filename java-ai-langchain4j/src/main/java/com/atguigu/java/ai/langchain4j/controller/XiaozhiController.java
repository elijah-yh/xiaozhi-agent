package com.atguigu.java.ai.langchain4j.controller;

import com.atguigu.java.ai.langchain4j.bean.ChatForm;
import com.atguigu.java.ai.langchain4j.guardrail.SafeInputGuardrail;
import com.atguigu.java.ai.langchain4j.service.ChatService;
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

@Tag(name = "硅谷小智")
@CrossOrigin
@RestController
@RequestMapping("/xiaozhi")
public class XiaozhiController {

    @Autowired
    private ChatService chatService;

    @Autowired
    private MongoChatMemoryStore mongoChatMemoryStore;

    @Autowired
    private SafeInputGuardrail safeInputGuardrail;

    /**
     * 对话接口：前端把会话 ID 和问题发过来，这里做输入护轨后转交对话编排，并把流式结果原样返回。
     * Controller 只做转发，意图分诊和 Agent 分派在 ChatService 里。
     */
    // produces = text/stream：告诉浏览器这是流式响应，边收边显示，不等全部生成完
    @Operation(summary = "对话")
    @PostMapping(value = "/chat", produces = "text/stream;charset=utf-8")
    public Flux<String> chat(@RequestBody ChatForm chatForm) {
        if (!safeInputGuardrail.validate(UserMessage.from(chatForm.getMessage())).isSuccess()) {
            return Flux.just(SafeInputGuardrail.BLOCKED_TIP);
        }
        // memoryId 决定用哪份记忆（前端本地保存，同一会话一直传同一个值）；message 是本轮问题
        return chatService.chat(chatForm.getMemoryId(), chatForm.getMessage());
    }

    @Operation(summary = "删除会话记忆")
    @DeleteMapping("/memory/{memoryId}")
    public String deleteMemory(@PathVariable("memoryId") Long memoryId) {
        mongoChatMemoryStore.deleteMessages(memoryId);
        return "删除成功";
    }
}
