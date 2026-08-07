package com.youkeda.assistant.infrastructure.mcp.notion;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NotionNotePublisherTest {

    @Test
    void shouldFormatDateTimeWithMillisecondsAndExplicitOffset() {
        LocalDateTime value = LocalDateTime.of(2026, 8, 3, 16, 17, 18, 123_456_789);

        String formatted = NotionNotePublisher.formatDateTime(value);

        assertThat(formatted).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}[+-]\\d{2}:\\d{2}");
        assertThat(OffsetDateTime.parse(formatted).getOffset())
                .isEqualTo(ZoneId.systemDefault().getRules().getOffset(value));
    }

    @Test
    void shouldUseExpandedSqliteColumnsForNotionDateTime() {
        LocalDateTime value = LocalDateTime.of(2026, 8, 3, 16, 17, 18);
        Map<String, Object> properties = new LinkedHashMap<>();

        NotionNotePublisher.putDateTime(properties, "保存时间", value);

        assertThat(properties).containsEntry("date:保存时间:start",
                        NotionNotePublisher.formatDateTime(value))
                .containsEntry("date:保存时间:end", null)
                .containsEntry("date:保存时间:is_datetime", 1)
                .doesNotContainKey("保存时间");
    }

    @Test
    void shouldStoreDynamicTagsAsRichText() {
        assertThat(NotionNotePublisher.formatTags(List.of("Java", "Spring Boot", "Notion")))
                .isEqualTo("Java、Spring Boot、Notion");
    }
}
