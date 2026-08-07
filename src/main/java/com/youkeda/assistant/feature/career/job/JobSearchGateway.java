package com.youkeda.assistant.feature.career.job;

/** 招聘职位查询端口，由受控的外层 MCP 适配器实现。 */
public interface JobSearchGateway {

    String searchLiepinJobs(String keyword, String city, int limit);

    String readLiepinJob(String jobUrl);
}
