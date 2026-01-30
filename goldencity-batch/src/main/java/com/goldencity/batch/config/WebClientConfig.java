package com.goldencity.batch.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.DefaultUriBuilderFactory;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

// WebClient 설정
// 외부 API 호출용
@Configuration
public class WebClientConfig {

    @Value("${api.gyeongju.timeout.connect:10000}")
    private int connectTimeout;

    @Value("${api.gyeongju.timeout.read:30000}")
    private int readTimeout;

    @Bean
    public WebClient webClient() {
        // 인코딩 방지 추가 > 웹클라이언트가 멋대로 내 서비스키를 인코딩을 해서 막음.
        DefaultUriBuilderFactory factory = new DefaultUriBuilderFactory();
        factory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.NONE);

        // HttpClient 설정 (타임아웃)
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeout)
                .responseTimeout(Duration.ofMillis(readTimeout))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(readTimeout, TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(connectTimeout, TimeUnit.MILLISECONDS))
                );

        return WebClient.builder()
                .uriBuilderFactory(factory) // 공통 factory 설정
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                // [추가] 메모리 버퍼 크기 확장 (10MB)
                .codecs(configurer -> configurer
                        .defaultCodecs()
                        .maxInMemorySize(10 * 1024 * 1024)
                )
                .build();
    }
}