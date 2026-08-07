package com.youkeda.assistant.channel.wechat.outbound;

/** 微信渠道可发送的回复命令。 */
public sealed interface WeChatReply permits WeChatReply.TextReply,
        WeChatReply.ImageReply, WeChatReply.FileReply, WeChatReply.NoReply {

    record TextReply(String text) implements WeChatReply {}

    record ImageReply(byte[] bytes, String fileName) implements WeChatReply {
        public ImageReply {
            bytes = bytes == null ? new byte[0] : bytes.clone();
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    record FileReply(byte[] bytes, String fileName) implements WeChatReply {
        public FileReply {
            bytes = bytes == null ? new byte[0] : bytes.clone();
        }
        @Override public byte[] bytes() { return bytes.clone(); }
    }

    record NoReply() implements WeChatReply {}
}
