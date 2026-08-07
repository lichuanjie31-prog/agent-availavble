package com.youkeda.assistant.feature.travel.ride;

import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DidiRideToolTest {

    private DidiRideGateway gateway;
    private DidiRideTool tool;

    @BeforeEach
    void setUp() {
        gateway = mock(DidiRideGateway.class);
        tool = new DidiRideTool(gateway, new ToolRateLimiter());
    }

    @Test
    void searchesPlaceWithOptionalReferenceLocation() {
        when(gateway.searchPlace("北京西站", "北京市", "116.32,39.89"))
                .thenReturn("places");

        String result = tool.searchDidiPlace(
                " 北京西站 ", " 北京市 ", " 116.32,39.89 ");

        assertEquals("places", result);
        verify(gateway).searchPlace("北京西站", "北京市", "116.32,39.89");
    }

    @Test
    void keepsEveryCoordinateAsTextWhenEstimating() {
        when(gateway.estimateRide("116.321", "39.895", "北京西站",
                "116.306", "40.052", "西二旗"))
                .thenReturn("estimate");

        String result = tool.estimateDidiRide(
                "116.321", "39.895", "北京西站",
                "116.306", "40.052", "西二旗");

        assertEquals("estimate", result);
        verify(gateway).estimateRide("116.321", "39.895", "北京西站",
                "116.306", "40.052", "西二旗");
    }

    @Test
    void rejectsOutOfRangeCoordinateBeforeCallingGateway() {
        String result = tool.estimateDidiRide(
                "181", "39.895", "北京西站",
                "116.306", "40.052", "西二旗");

        assertTrue(result.contains("起点经度超出有效范围"));
        verifyNoInteractions(gateway);
    }

    @Test
    void generatesGenericLinkWhenProductCategoryIsNotSpecified() {
        when(gateway.generateRideAppLink(
                "116.321", "39.895", "116.306", "40.052", null))
                .thenReturn("link");

        String result = tool.generateDidiRideAppLink(
                "116.321", "39.895", "116.306", "40.052", " ");

        assertEquals("link", result);
        verify(gateway).generateRideAppLink(
                "116.321", "39.895", "116.306", "40.052", null);
    }
}
