package com.youkeda.assistant.infrastructure.qwen.service;

public interface ImageGenService {

    /**
     * 根据 prompt 生成图片，返回图片字节数组
     */
    byte[] generate(String prompt);
}
