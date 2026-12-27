package com.atguigu.java.ai.langchain4j.rag;

import dev.langchain4j.community.model.dashscope.QwenChatModel;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * 图片文字提取器：用 Qwen-VL 多模态模型识别图片里的文字，把图片转成可切分、可向量化的纯文本。
 */
@Component
public class ImageTextExtractor {

    private static final Map<String, String> IMAGE_MIME_TYPES = Map.of(
            ".png", "image/png",
            ".jpg", "image/jpeg",
            ".jpeg", "image/jpeg",
            ".bmp", "image/bmp",
            ".webp", "image/webp");

    private static final String OCR_PROMPT = """
            请识别图片中的全部文字，按原有顺序输出，保留标题、表格行列和关键信息；
            不要总结、不要解释、不要补充图片里没有的内容。""";

    private final ChatModel visionModel;

    public ImageTextExtractor(
            @Value("${langchain4j.community.dashscope.chat-model.api-key:}") String apiKey,
            @Value("${knowledge.image.model-name:qwen-vl-ocr}") String modelName) {
        this.visionModel = QwenChatModel.builder()
                .apiKey(apiKey)
                .modelName(modelName)
                .isMultimodalModel(true)
                .temperature(0.0f)
                .build();
    }

    /**
     * 提取图片中的全部文字，返回纯文本；图片格式不支持或文件不存在时抛出明确异常。
     */
    public String extractText(Path imagePath) {
        if (!Files.isRegularFile(imagePath)) {
            throw new IllegalArgumentException("图片文件不存在：" + imagePath);
        }
        String mimeType = IMAGE_MIME_TYPES.get(extensionOf(imagePath));
        if (mimeType == null) {
            throw new IllegalArgumentException("不支持的图片格式：" + imagePath.getFileName());
        }

        ChatResponse response = visionModel.chat(ChatRequest.builder()
                .messages(UserMessage.from(OCR_PROMPT, ImageContent.from(imagePath, mimeType)))
                .build());
        String text = response.aiMessage().text();
        return text == null ? "" : text.trim();
    }

    /**
     * 取图片路径的小写扩展名（含点）。
     */
    private String extensionOf(Path path) {
        String fileName = path.getFileName().toString();
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(dotIndex).toLowerCase(Locale.ROOT) : "";
    }
}
