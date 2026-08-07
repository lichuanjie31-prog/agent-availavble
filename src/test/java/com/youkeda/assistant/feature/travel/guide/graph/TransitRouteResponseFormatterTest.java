package com.youkeda.assistant.feature.travel.guide.graph;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransitRouteResponseFormatterTest {

    @Test
    void formatsRouteJsonForWechat() {
        String formatted = TransitRouteResponseFormatter.format("""
                {"origin":"北京市丰台区北京西站","destination":"北京市海淀区西二旗地铁站",
                 "路线方案":[{"方案":1,"预估费用":"5.0元","总耗时":"72分钟",
                 "总距离":"23200米","步行距离":"800米","换乘步骤":[
                 {"type":"地铁","line":"地铁7号线","from":"北京西站","to":"双井"},
                 {"type":"步行","distance":"300米","duration":"4分钟"}]}]}
                """);

        assertTrue(formatted.contains("起点：北京市丰台区北京西站"));
        assertTrue(formatted.contains("方案 1"));
        assertTrue(formatted.contains("🚌 地铁7号线：北京西站 → 双井"));
        assertTrue(formatted.contains("🚶 步行 300米"));
        assertFalse(formatted.contains("\"路线方案\""));
    }
}
