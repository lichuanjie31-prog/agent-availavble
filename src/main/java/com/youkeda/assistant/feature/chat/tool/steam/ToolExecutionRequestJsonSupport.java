package com.youkeda.assistant.feature.chat.tool.steam;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import org.springframework.boot.jackson.JsonComponent;

import java.io.IOException;

/**
 * 为 LangChain4j 的 ToolExecutionRequest 注册 Jackson 序列化/反序列化支持。
 * <p>
 * ToolExecutionRequest 的访问器是 id()/name()/arguments() 风格（类似 Java record），
 * 不符合 Jackson 默认的 getId()/getName()/getArguments() Bean 命名规范。
 * 此组件通过 Spring Boot 的 @JsonComponent 自动注册到全局 ObjectMapper，
 * 使得 AgentMemoryManager 等处的 Jackson 序列化/反序列化不再报错。
 */
@JsonComponent
public class ToolExecutionRequestJsonSupport {

    public static final class Serializer extends JsonSerializer<ToolExecutionRequest> {
        @Override
        public void serialize(ToolExecutionRequest req, JsonGenerator gen,
                              SerializerProvider provider) throws IOException {
            gen.writeStartObject();
            gen.writeStringField("id", req.id());
            gen.writeStringField("name", req.name());
            gen.writeStringField("arguments", req.arguments());
            gen.writeEndObject();
        }
    }

    public static final class Deserializer extends JsonDeserializer<ToolExecutionRequest> {
        @Override
        public ToolExecutionRequest deserialize(JsonParser p, DeserializationContext ctxt)
                throws IOException {
            JsonNode node = p.getCodec().readTree(p);
            return ToolExecutionRequest.builder()
                    .id(node.get("id").asText())
                    .name(node.get("name").asText())
                    .arguments(node.get("arguments").asText())
                    .build();
        }
    }
}
