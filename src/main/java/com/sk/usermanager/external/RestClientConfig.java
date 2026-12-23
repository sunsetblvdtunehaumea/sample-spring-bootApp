package com.sk.usermanager.external;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
public class RestClientConfig {

    /** RestClient for the public REST service, with explicit connect and read timeouts. */
    @Bean
    RestClient worldBankRestClient(ExternalProperties props) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(props.rest().connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(props.rest().readTimeout());
        return RestClient.builder()
                .baseUrl(props.rest().baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
