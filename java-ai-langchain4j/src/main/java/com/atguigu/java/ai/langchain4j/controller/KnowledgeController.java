package com.atguigu.java.ai.langchain4j.controller;

import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Tag(name = "知识库管理")
@CrossOrigin
@RestController
@RequestMapping("/knowledge")
public class KnowledgeController {

    @Autowired
    private KnowledgeService knowledgeService;

    /**
     * 知识库上传接口：把指定的文档灌入向量库，供 Agent 之后检索。
     * Controller 只负责接参和转发，具体入库逻辑在 KnowledgeService。
     */
    @Operation(summary = "上传知识库")
    @PostMapping("/upload")
    public String upload(@RequestBody(required = false) List<String> filePaths) {
        log.info("收到知识库上传请求");
        // filePaths 为 null（不传请求体）时，Service 会用默认的 3 份知识库文档
        knowledgeService.upload(filePaths);
        return "上传成功";
    }
}
