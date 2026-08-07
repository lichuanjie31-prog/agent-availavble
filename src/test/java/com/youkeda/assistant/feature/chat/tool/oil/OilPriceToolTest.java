package com.youkeda.assistant.feature.chat.tool.oil;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OilPriceToolTest {

    @Test
    void normalizesProvinceAndFormatsPrices() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(queryParam("key", "token"))
                .andExpect(request -> assertThat(URLDecoder.decode(
                        request.getURI().getRawQuery(), StandardCharsets.UTF_8))
                        .contains("prov=湖北"))
                .andRespond(withSuccess("""
                        {"code":200,"msg":"success","result":{"prov":"湖北","p0":"6.40",
                        "p89":"5.40","p92":"6.79","p95":"7.26","p98":"7.85",
                        "time":"2026-07-23 10:00:00"}}
                        """, MediaType.APPLICATION_JSON));

        String result = new OilPriceTool(builder, new ObjectMapper(), "token",
                "https://apis.tianapi.com").getOilPrice("湖北省");

        assertThat(result).contains("湖北实时油价", "92号汽油：6.79", "0号柴油：6.40");
        server.verify();
    }
}
