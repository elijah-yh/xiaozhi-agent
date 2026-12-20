package com.atguigu.java.ai.langchain4j;

import com.atguigu.java.ai.langchain4j.service.KnowledgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 知识库向量化上传工具：复用生产灌库链路（切分 + 元数据 + 入库），保证测试灌库与正式灌库口径一致。
 */
@SpringBootTest
public class KnowledgeUploadTest {

    @Autowired
    private KnowledgeService knowledgeService;

    @Test
    public void uploadKnowledgeLibrary() {
        // 传 null 走默认的 3 份知识库文档
        knowledgeService.upload(null);
    }
}
