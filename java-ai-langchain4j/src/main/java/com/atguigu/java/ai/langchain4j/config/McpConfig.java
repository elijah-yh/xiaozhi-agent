package com.atguigu.java.ai.langchain4j.config;

import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * MCP 配置：接入智谱开放平台的「联网搜索」MCP 服务器，把 webSearchBaidu 等搜索工具
 * 打包成 McpToolProvider，供 Agent 通过 toolProvider 引用。
 */
@Configuration
public class McpConfig {

    @Value("${zhipu.mcp.api-key}")
    private String zhipuMcpApiKey;

    /**
     * 创建 MCP 工具提供者：连接智谱联网搜索 MCP 服务器，把它的工具统一交给 Agent 调用。
     */
    @Bean
    McpToolProvider mcpToolProvider() {
        // 1. 传输层：用 Streamable HTTP 连智谱 MCP 端点，鉴权头带上 API Key
        McpTransport transport = StreamableHttpMcpTransport.builder()
                .url("https://open.bigmodel.cn/api/mcp/web_search/mcp")
                .customHeaders(Map.of("Authorization", "Bearer " + zhipuMcpApiKey))
                .build();
        // 2. 客户端：显式指定协议版本 2024-11-05（智谱服务器返回的版本），跳过自动探测
        McpClient mcpClient = DefaultMcpClient.builder()
                .key("zhipu-web-search")
                .protocolVersion("2024-11-05")
                .transport(transport)
                .build();
        // 3. 工具提供者：把该客户端的工具打包，供 Agent 的 toolProvider 引用
        return McpToolProvider.builder()
                .mcpClients(mcpClient)
                .build();
    }
}
