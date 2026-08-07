package com.youkeda.assistant.channel.wechat.outbound;

import com.youkeda.assistant.platform.agent.model.AgentResult;
import com.youkeda.assistant.channel.wechat.client.WeChatClientRouter;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 微信回复发送边界，核心结果在此处转换为 SDK 调用。 */
@Component
public class WeChatOutboundAdapter {
    private final WeChatResultMapper resultMapper;
    private final WeChatClientRouter clientRouter;

    public WeChatOutboundAdapter(WeChatResultMapper resultMapper,
                                 WeChatClientRouter clientRouter) {
        this.resultMapper = resultMapper;
        this.clientRouter = clientRouter;
    }

    public boolean send(String accountId, String recipientId, AgentResult result)
            throws IOException {
        if (result instanceof AgentResult.CompositeResult composite) {
            boolean sent = false;
            for (AgentResult item : composite.results()) {
                sent |= send(accountId, recipientId, item);
            }
            return sent;
        }
        WeChatReply reply = resultMapper.map(result);
        if (reply instanceof WeChatReply.NoReply) {
            return false;
        }
        if (reply instanceof WeChatReply.TextReply text) {
            clientRouter.sendText(accountId, recipientId, text.text());
        } else if (reply instanceof WeChatReply.ImageReply image) {
            clientRouter.sendImage(accountId, recipientId, image.bytes(), image.fileName(), "");
        } else if (reply instanceof WeChatReply.FileReply file) {
            clientRouter.sendFile(accountId, recipientId, file.bytes(), file.fileName(), "");
        }
        return true;
    }
}
