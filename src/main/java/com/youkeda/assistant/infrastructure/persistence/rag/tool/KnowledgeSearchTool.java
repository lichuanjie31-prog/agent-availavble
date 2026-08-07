package com.youkeda.assistant.infrastructure.persistence.rag.tool;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.infrastructure.persistence.rag.service.RagRetrievalService;
import com.youkeda.assistant.infrastructure.persistence.rag.vector.RetrievedChunk;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.util.List;

/** 向 Agent 暴露当前微信账号私有知识库的语义检索能力。 */
@Component
@ToolBean
public class KnowledgeSearchTool {
    private final RagRetrievalService retrievalService;

    public KnowledgeSearchTool(RagRetrievalService retrievalService) {
        this.retrievalService = retrievalService;
    }

    /** 从当前工具执行上下文解析微信账号，并返回带来源的相关片段。 */
    @Tool("搜索当前微信账号绑定的私有知识库。用户提到已上传文件、文件名、文件里面、原文、文档、资料、知识库，或追问此前文件内容时必须调用。回答时必须依据检索片段并引用返回的文件名；不得用通用知识猜测文件内容。")
    public String searchKnowledge(
            @P("需要在知识库中检索的完整自然语言问题") String query,
            @P(value = "返回片段数量，默认 5，最大 10", required = false) Integer limit) {
        try {
            String accountId = ToolExecutionContextHolder.require().knowledgeAccountId();
            List<RetrievedChunk> chunks = retrievalService.search(accountId, null, query,
                    limit == null ? 5 : Math.min(limit, 10));
            if (chunks.isEmpty()) return "知识库中没有找到相关内容。";
            StringBuilder result = new StringBuilder("知识库检索结果：\n");
            for (int index = 0; index < chunks.size(); index++) {
                RetrievedChunk chunk = chunks.get(index);
                result.append("\n[").append(index + 1).append("] 来源：")
                        .append(chunk.fileName()).append("，片段 ")
                        .append(chunk.chunkIndex() + 1).append("，相关度 ")
                        .append(String.format("%.3f", chunk.score())).append('\n')
                        .append(chunk.content()).append('\n');
            }
            return result.toString();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return "知识库检索暂不可用：" + e.getMessage();
        }
    }
}
