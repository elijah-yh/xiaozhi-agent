package com.atguigu.java.ai.langchain4j.service;

import java.util.List;

/**
 * 知识库上传的业务契约，具体实现见 KnowledgeServiceImpl。
 */
public interface KnowledgeService {

    /**
     * 把文档灌入向量库。
     *
     * @param filePaths 文档路径列表，为空则使用默认知识库文档
     */
    void upload(List<String> filePaths);
}
