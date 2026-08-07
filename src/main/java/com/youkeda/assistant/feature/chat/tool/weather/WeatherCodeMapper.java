package com.youkeda.assistant.feature.chat.tool.weather;

/**
 * Open-Meteo WMO 天气代码转换。
 */
public final class WeatherCodeMapper {

    private WeatherCodeMapper() {
    }

    public static String toChinese(int code) {
        return switch (code) {
            case 0 -> "晴";
            case 1 -> "大致晴朗";
            case 2 -> "局部多云";
            case 3 -> "阴";

            case 45, 48 -> "有雾";

            case 51 -> "轻微毛毛雨";
            case 53 -> "中等毛毛雨";
            case 55 -> "强毛毛雨";

            case 56 -> "轻微冻毛毛雨";
            case 57 -> "强冻毛毛雨";

            case 61 -> "小雨";
            case 63 -> "中雨";
            case 65 -> "大雨";

            case 66 -> "轻微冻雨";
            case 67 -> "强冻雨";

            case 71 -> "小雪";
            case 73 -> "中雪";
            case 75 -> "大雪";
            case 77 -> "米雪";

            case 80 -> "小阵雨";
            case 81 -> "中等阵雨";
            case 82 -> "强阵雨";

            case 85 -> "小阵雪";
            case 86 -> "大阵雪";

            case 95 -> "雷雨";
            case 96 -> "雷雨伴轻微冰雹";
            case 99 -> "雷雨伴强冰雹";

            default -> "未知天气";
        };
    }
}