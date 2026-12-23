package com.sk.usermanager.external;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Settings for the outbound REST and SOAP calls (see application.yml, prefix "external"). */
@ConfigurationProperties(prefix = "external")
public record ExternalProperties(Rest rest, Soap soap) {

    public record Rest(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Soap(String uri, Duration connectTimeout, Duration readTimeout) {
    }
}
