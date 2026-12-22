package com.atguigu.java.ai.langchain4j.config;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP 配置：智谱联网搜索的 MCP 客户端已由 starter 按 application.yml 里的
 * spring.ai.mcp.client.streamable-http.connections.zhipu-web-search 自动创建，
 * 这里只补一个请求定制器，给发出去的请求带上鉴权头。
 */
@Configuration
public class McpConfig {

    @Value("${zhipu.mcp.api-key}")
    private String zhipuMcpApiKey;

    /**
     * 每个 MCP HTTP 请求都加上 Authorization: Bearer <API Key>，通过智谱服务器的鉴权。
     */
    @Bean
    McpSyncHttpClientRequestCustomizer zhipuAuthCustomizer() {
        return (requestBuilder, method, uri, body, context) ->
                requestBuilder.header("Authorization", "Bearer " + zhipuMcpApiKey);
    }
}
