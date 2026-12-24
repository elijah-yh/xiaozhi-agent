package com.atguigu.java.ai.langchain4j.config;

import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * MCP 配置：智谱联网搜索的 MCP 客户端已由 starter 按 application.yml 里的
 * spring.ai.mcp.client.streamable-http.connections.zhipu-web-search 自动创建，
 * 这里补鉴权头和协议版本兼容。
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

    /**
     * 智谱 MCP 服务端仍返回 2024-11-05，MCP SDK 2.2.1 默认不声明该版本，
     * 补上旧版本避免握手时 Unsupported protocol version。
     */
    @Bean
    McpClientCustomizer<HttpClientStreamableHttpTransport.Builder> zhipuProtocolVersionCustomizer() {
        return (clientName, builder) -> builder.supportedProtocolVersions(
                List.of("2024-11-05", "2025-03-26", "2025-06-18", "2025-11-25"));
    }
}
