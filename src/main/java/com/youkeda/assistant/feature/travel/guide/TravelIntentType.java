package com.youkeda.assistant.feature.travel.guide;

/**
 * 旅游意图类型。
 *
 * <p>根据用户输入的关键词自动判断属于哪种查询，决定后续的信息收集策略。</p>
 *
 * <ul>
 *   <li>TRIP_PLANNING — 行程规划（攻略、景点、美食等综合性查询）</li>
 *   <li>TICKET_QUERY — 门票/票价查询</li>
 *   <li>TRANSIT_QUERY — 交通路线查询</li>
 *   <li>GENERAL_QUERY — 通用旅游咨询（兜底）</li>
 * </ul>
 */
public enum TravelIntentType {
    TRIP_PLANNING,
    TICKET_QUERY,
    TRANSIT_QUERY,
    GENERAL_QUERY
}
