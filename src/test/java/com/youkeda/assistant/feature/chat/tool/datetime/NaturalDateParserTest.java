package com.youkeda.assistant.feature.chat.tool.datetime;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class NaturalDateParserTest {
    private static final LocalDateTime THURSDAY = LocalDateTime.of(2026, 7, 23, 15, 30);

    @Test
    void parsesWeekExpressionsByCalendarWeek() {
        assertThat(NaturalDateParser.parse("下周五", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 7, 31, 0, 0));
        assertThat(NaturalDateParser.parse("上周五", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 7, 17, 0, 0));
        assertThat(NaturalDateParser.parse("这周五", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 7, 24, 0, 0));
    }

    @Test
    void doesNotTreatWeekdayOrDateNumberAsHour() {
        assertThat(NaturalDateParser.parse("下星期五", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 7, 31, 0, 0));
        assertThat(NaturalDateParser.parse("8月1日", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 8, 1, 0, 0));
    }

    @Test
    void keepsExplicitTimeInWeekExpression() {
        assertThat(NaturalDateParser.parse("下周五下午三点", THURSDAY, "Asia/Shanghai"))
                .isEqualTo(LocalDateTime.of(2026, 7, 31, 15, 0));
    }
}
