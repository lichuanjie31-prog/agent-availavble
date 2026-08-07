package com.youkeda.assistant.feature.chat.tool.news;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NewsToolTest {

    @Test
    void searchesAndFormatsTheNewsApiResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(queryParam("key", "token"))
                .andExpect(queryParam("word", "OpenAI"))
                .andExpect(queryParam("num", "5"))
                .andExpect(queryParam("form", "1"))
                .andRespond(withSuccess("""
                        {"code":200,"msg":"success","result":{"list":[
                        {"title":"标题","source":"示例来源","ctime":"2026-07-23",
                        "description":"简介","url":"https://example.com/news"}]}}
                        """, MediaType.APPLICATION_JSON));

        String result = new NewsTool(builder, new ObjectMapper(), "token",
                "https://apis.tianapi.com").searchNews("OpenAI", "zh", 5);

        assertThat(result).contains("标题：标题", "来源：示例来源", "简介：简介");
        server.verify();
    }
}
