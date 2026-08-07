package com.youkeda.assistant.feature.housing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.feature.chat.tool.document.CreateDocumentTool;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.tool.HousingScoreTool;
import com.youkeda.assistant.feature.housing.tool.aroundsearch.AroundSearchTool;
import com.youkeda.assistant.feature.travel.didi.TransitRouteTool;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HousingDataServiceCacheTest {
    @Test
    void reusesIdenticalSurroundingQueryWithinTtl() {
        AroundSearchTool around = mock(AroundSearchTool.class);
        when(around.searchAround("杭州", "地铁站", 2000)).thenReturn("result");
        HousingDataService service = new HousingDataService(around,
                mock(TransitRouteTool.class), mock(HousingScoreTool.class),
                mock(CreateDocumentTool.class), new ObjectMapper(),
                new HousingDecisionProperties());

        assertEquals("result", service.querySurrounding("杭州", "地铁站", 2000));
        assertEquals("result", service.querySurrounding(" 杭州 ", "地铁站", 2000));

        verify(around).searchAround("杭州", "地铁站", 2000);
    }
}
