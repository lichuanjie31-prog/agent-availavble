package com.youkeda.assistant.feature.travel.ride;

/** 滴滴出行能力端口，由外层 MCP 适配器实现。 */
public interface DidiRideGateway {

    String searchPlace(String keywords, String city, String location);

    String estimateRide(
            String fromLng,
            String fromLat,
            String fromName,
            String toLng,
            String toLat,
            String toName);

    String generateRideAppLink(
            String fromLng,
            String fromLat,
            String toLng,
            String toLat,
            String productCategory);
}
