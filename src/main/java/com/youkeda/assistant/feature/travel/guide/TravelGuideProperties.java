package com.youkeda.assistant.feature.travel.guide;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
/*
旅游攻略Agent Loop的配置属性

 */
@ConfigurationProperties(prefix = "agent.loop.travel-guide")
@Validated
public record TravelGuideProperties
        (
                //是否执行此步骤
                @DefaultValue("false") boolean enabled,
                //单次执行的最大步骤数,防止死循环
                @DefaultValue("15") @Min(1) @Max(100) int maxSteps,
                //单次操作的最大重试次数
                @DefaultValue("3") @Min(0) @Max(10) int maxRetries,
                //单次操作的超时时间
                @DefaultValue("120s") @NotNull Duration timeout
        ){}
