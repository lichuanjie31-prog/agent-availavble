package com.youkeda.assistant.channel.wechat.outbound;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.springframework.stereotype.Component;

/** 将渠道无关结果转换为微信发送命令。 */
@Component
public class WeChatResultMapper {

    public WeChatReply map(AgentResult result) {
        if (result == null || result instanceof AgentResult.NoReplyResult) {
            return new WeChatReply.NoReply();
        }
        if (result instanceof AgentResult.TextResult text) {
            return new WeChatReply.TextReply(text.text());
        }
        if (result instanceof AgentResult.ImageResult image) {
            return new WeChatReply.ImageReply(image.bytes(), image.fileName());
        }
        if (result instanceof AgentResult.VoiceResult voice) {
            return new WeChatReply.FileReply(voice.bytes(), voice.fileName());
        }
        if (result instanceof AgentResult.FileResult file) {
            return new WeChatReply.FileReply(file.bytes(), file.fileName());
        }
        if (result instanceof AgentResult.MissingInformationResult missing) {
            return new WeChatReply.TextReply(missing.prompt());
        }
        if (result instanceof AgentResult.PendingApprovalResult pending) {
            return new WeChatReply.TextReply(pending.prompt());
        }
        AgentResult.ErrorResult error = (AgentResult.ErrorResult) result;
        return new WeChatReply.TextReply(error.safeMessage());
    }
}
