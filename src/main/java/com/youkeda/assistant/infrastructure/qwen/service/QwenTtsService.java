package com.youkeda.assistant.infrastructure.qwen.service;

/** 封装千问语音合成和语音识别能力。 */
public interface QwenTtsService {

    /**
     * 将文本合成为 WAV 音频。
     *
     * @param text 待合成文本
     * @return WAV 音频字节
     */
    byte[] synthesize(String text);

    /**
     * 将音频识别为文本。
     *
     * @param audioBytes 音频字节
     * @param format 音频格式，例如 wav 或 mp3
     * @return 识别出的文本
     */
    String asr(byte[] audioBytes, String format);
}
