package com.youkeda.assistant.feature.chat.tool.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/**
 * Open-Meteo API 客户端。
 * <p>
 * 负责：
 * 1. 根据城市名称查询经纬度（通过地理编码 API）
 * 2. 根据经纬度查询当前天气（通过天气预报 API）
 * <p>
 * Open-Meteo 是一个免费的开源天气 API，无需 API Key。
 *
 * @see <a href="https://open-meteo.com/">Open-Meteo 官网</a>
 */
@Component  // 标记为 Spring Bean，可被自动扫描和依赖注入
public class OpenMeteoClient {

    // 地理编码 API 基础地址：将地名转换为经纬度坐标
    private static final String GEOCODING_URL =
            "https://geocoding-api.open-meteo.com";
    // 天气预报 API 基础地址：根据经纬度获取天气数据
    private static final String FORECAST_URL =
            "https://api.open-meteo.com";
    // 历史天气 API 基础地址：查询历史天气数据
    private static final String ARCHIVE_URL =
            "https://archive-api.open-meteo.com";

    private final RestClient geocodingClient;
    private final RestClient forecastClient;
    private final RestClient archiveClient;
    private final ObjectMapper objectMapper;

    //Spring 自动注入依赖
    public OpenMeteoClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper   //Jackson 的 ObjectMapper，用于 JSON 处理
    ) {
        this.geocodingClient = restClientBuilder
                .baseUrl(GEOCODING_URL)
                .build();
        // 构建地理编码客户端：设置基础 URL
        this.forecastClient = restClientBuilder
                .baseUrl(FORECAST_URL)
                .build();
        // 构建历史天气客户端：设置基础 URL
        this.archiveClient = restClientBuilder
                .baseUrl(ARCHIVE_URL)
                .build();
        // 构建天气预报客户端：设置基础 URL
        this.objectMapper = objectMapper;
    }

    /**
     * 查询城市当前天气。
     *
     * @param city 城市名称
     * @return 城市不存在时返回 Optional.empty()
     */
    public Optional<JsonNode> getCurrentWeather(String city) {
        JsonNode location = searchLocation(city);

        if (location == null) {
            return Optional.empty();
        }

        double latitude = location.path("latitude").asDouble();
        double longitude = location.path("longitude").asDouble();

        JsonNode response = forecastClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/forecast")
                        .queryParam("latitude", latitude)
                        .queryParam("longitude", longitude)
                        .queryParam(
                                "current",
                                String.join(",",
                                        "temperature_2m",
                                        "relative_humidity_2m",
                                        "apparent_temperature",
                                        "weather_code",
                                        "wind_speed_10m"
                                )
                        )
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            throw new IllegalStateException("天气接口返回空数据");
        }

        JsonNode current = response.path("current");

        if (current.isMissingNode() || current.isNull()) {
            throw new IllegalStateException("天气接口缺少 current 数据");
        }

        JsonNode units = response.path("current_units");

        var data = objectMapper.createObjectNode();

        data.put("city", location.path("name").asText(city));
        data.put("country", location.path("country").asText(""));
        data.put("region", location.path("admin1").asText(""));

        data.put("latitude", latitude);
        data.put("longitude", longitude);

        data.put(
                "temperature",
                current.path("temperature_2m").asDouble()
        );

        data.put(
                "temperatureUnit",
                units.path("temperature_2m").asText("°C")
        );

        data.put(
                "apparentTemperature",
                current.path("apparent_temperature").asDouble()
        );

        data.put(
                "apparentTemperatureUnit",
                units.path("apparent_temperature").asText("°C")
        );

        data.put(
                "humidity",
                current.path("relative_humidity_2m").asInt()
        );

        data.put(
                "humidityUnit",
                units.path("relative_humidity_2m").asText("%")
        );

        data.put(
                "windSpeed",
                current.path("wind_speed_10m").asDouble()
        );

        data.put(
                "windSpeedUnit",
                units.path("wind_speed_10m").asText("km/h")
        );

        int weatherCode = current.path("weather_code").asInt(-1);

        data.put("weatherCode", weatherCode);
        data.put(
                "condition",
                WeatherCodeMapper.toChinese(weatherCode)
        );

        data.put(
                "observationTime",
                current.path("time").asText("")
        );

        return Optional.of(data);
    }

    /**
     * 查询历史天气。
     *
     * @param city 城市名称
     * @param date 日期，格式 yyyy-MM-dd
     * @return 城市不存在时返回 Optional.empty()
     */
    public Optional<JsonNode> getHistoryWeather(String city, String date) {
        JsonNode location = searchLocation(city);

        if (location == null) {
            return Optional.empty();
        }

        double latitude = location.path("latitude").asDouble();
        double longitude = location.path("longitude").asDouble();

        JsonNode response = archiveClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/archive")
                        .queryParam("latitude", latitude)
                        .queryParam("longitude", longitude)
                        .queryParam("start_date", date)
                        .queryParam("end_date", date)
                        .queryParam(
                                "daily",
                                String.join(",",
                                        "temperature_2m_max",
                                        "temperature_2m_min",
                                        "apparent_temperature_max",
                                        "apparent_temperature_min",
                                        "weather_code",
                                        "precipitation_sum",
                                        "wind_speed_10m_max"
                                )
                        )
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            throw new IllegalStateException("历史天气接口返回空数据");
        }

        JsonNode daily = response.path("daily");

        if (daily.isMissingNode() || daily.isNull()) {
            throw new IllegalStateException("历史天气接口缺少 daily 数据");
        }

        var data = objectMapper.createObjectNode();

        data.put("city", location.path("name").asText(city));
        data.put("country", location.path("country").asText(""));
        data.put("region", location.path("admin1").asText(""));
        data.put("latitude", latitude);
        data.put("longitude", longitude);
        data.put("date", date);

        // daily 数据是数组，取第一个元素
        JsonNode dailyData = daily.isArray() && !daily.isEmpty() ? daily.get(0) : daily;

        data.put("temperatureMax", dailyData.path("temperature_2m_max").asDouble());
        data.put("temperatureMin", dailyData.path("temperature_2m_min").asDouble());
        data.put("apparentTemperatureMax", dailyData.path("apparent_temperature_max").asDouble());
        data.put("apparentTemperatureMin", dailyData.path("apparent_temperature_min").asDouble());
        data.put("precipitation", dailyData.path("precipitation_sum").asDouble());
        data.put("windSpeedMax", dailyData.path("wind_speed_10m_max").asDouble());

        int weatherCode = dailyData.path("weather_code").asInt(-1);
        data.put("weatherCode", weatherCode);
        data.put("condition", WeatherCodeMapper.toChinese(weatherCode));

        data.put("temperatureUnit", "°C");
        data.put("precipitationUnit", "mm");
        data.put("windSpeedUnit", "km/h");

        return Optional.of(data);
    }

    /**
     * 查询未来天气预报。
     *
     * @param city 城市名称
     * @param date 日期，格式 yyyy-MM-dd
     * @return 城市不存在时返回 Optional.empty()
     */
    public Optional<JsonNode> getForecastWeather(String city, String date) {
        JsonNode location = searchLocation(city);

        if (location == null) {
            return Optional.empty();
        }

        double latitude = location.path("latitude").asDouble();
        double longitude = location.path("longitude").asDouble();

        JsonNode response = forecastClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/forecast")
                        .queryParam("latitude", latitude)
                        .queryParam("longitude", longitude)
                        .queryParam("start_date", date)
                        .queryParam("end_date", date)
                        .queryParam(
                                "daily",
                                String.join(",",
                                        "temperature_2m_max",
                                        "temperature_2m_min",
                                        "apparent_temperature_max",
                                        "apparent_temperature_min",
                                        "weather_code",
                                        "precipitation_sum",
                                        "wind_speed_10m_max"
                                )
                        )
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            throw new IllegalStateException("天气预报接口返回空数据");
        }

        JsonNode daily = response.path("daily");

        if (daily.isMissingNode() || daily.isNull()) {
            throw new IllegalStateException("天气预报接口缺少 daily 数据");
        }

        var data = objectMapper.createObjectNode();

        data.put("city", location.path("name").asText(city));
        data.put("country", location.path("country").asText(""));
        data.put("region", location.path("admin1").asText(""));
        data.put("latitude", latitude);
        data.put("longitude", longitude);
        data.put("date", date);

        // daily 数据是数组，找到对应日期的索引
        JsonNode dates = daily.path("time");
        int index = -1;
        if (dates.isArray()) {
            for (int i = 0; i < dates.size(); i++) {
                if (date.equals(dates.get(i).asText())) {
                    index = i;
                    break;
                }
            }
        }

        if (index < 0) {
            return Optional.empty();
        }

        data.put("temperatureMax", daily.path("temperature_2m_max").get(index).asDouble());
        data.put("temperatureMin", daily.path("temperature_2m_min").get(index).asDouble());
        data.put("apparentTemperatureMax", daily.path("apparent_temperature_max").get(index).asDouble());
        data.put("apparentTemperatureMin", daily.path("apparent_temperature_min").get(index).asDouble());
        data.put("precipitation", daily.path("precipitation_sum").get(index).asDouble());
        data.put("windSpeedMax", daily.path("wind_speed_10m_max").get(index).asDouble());

        int weatherCode = daily.path("weather_code").get(index).asInt(-1);
        data.put("weatherCode", weatherCode);
        data.put("condition", WeatherCodeMapper.toChinese(weatherCode));

        data.put("temperatureUnit", "°C");
        data.put("precipitationUnit", "mm");
        data.put("windSpeedUnit", "km/h");

        return Optional.of(data);
    }

    /**
     * 根据城市名查询第一个匹配地点。
     */
    private JsonNode searchLocation(String city) {
        JsonNode response = geocodingClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/search")
                        .queryParam("name", city)
                        .queryParam("count", 1)
                        .queryParam("language", "zh")
                        .queryParam("format", "json")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            return null;
        }

        JsonNode results = response.path("results");

        if (!results.isArray() || results.isEmpty()) {
            return null;
        }

        return results.get(0);
    }
}