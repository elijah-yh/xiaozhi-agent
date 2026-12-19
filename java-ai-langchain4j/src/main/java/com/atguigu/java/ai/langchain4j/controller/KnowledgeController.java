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

    @Operation(summary = "上传知识库")
    @PostMapping("/upload")
    public String upload(@RequestBody(required = false) List<String> filePaths) {
        log.info("收到知识库上传请求");
        knowledgeService.upload(filePaths);
        return "上传成功";
    }
}
