package com.goldencity.batch.client;

import com.goldencity.batch.client.dto.AccommodationApiDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import org.springframework.web.util.DefaultUriBuilderFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// 숙박 API 클라이언트
@Component
public class AccommodationApiClient {

    private static final Logger log = LoggerFactory.getLogger(AccommodationApiClient.class);

    private final WebClient webClient;
    private final String serviceKey;
    private final String baseUrl;
    private final String accommodationUrl;

    public AccommodationApiClient(
            WebClient webClient,
            @Value("${api.gyeongju.service-key}") String serviceKey,
            @Value("${api.gyeongju.base-url}") String baseUrl,
            @Value("${api.gyeongju.accommodation.url}") String accommodationUrl
    ) {
        // 인코딩 방지 설정
        DefaultUriBuilderFactory factory = new DefaultUriBuilderFactory();
        factory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.NONE);

        this.webClient = webClient.mutate().uriBuilderFactory(factory).build();
        this.serviceKey = serviceKey;
        this.baseUrl = baseUrl;
        this.accommodationUrl = accommodationUrl;
    }

    // 전체 숙박업소 데이터 수집
    public List<AccommodationApiDto.Item> fetchAllAccommodations() {
        List<AccommodationApiDto.Item> allItems = new ArrayList<>();
        int pageNo = 1;
        int numOfRows = 100;
        boolean hasMoreData = true;

        while (hasMoreData) {
            log.info("[숙박 API 호출] 페이지: {}, 요청 개수: {}", pageNo, numOfRows);

            AccommodationApiDto response = fetchPage(pageNo, numOfRows);

            if (response == null || response.getResponse() == null) {
                log.error("[API 응답 없음] 페이지: {}", pageNo);
                break;
            }

            String resultCode = response.getResponse().getHeader().getResultCode();
            if (!"00".equals(resultCode)) {
                String errorMsg = response.getResponse().getHeader().getResultMsg();
                log.error("[API 에러] 코드: {}, 메시지: {}", resultCode, errorMsg);
                throw new RuntimeException("외부 API 호출 실패: " + errorMsg);
            }

            AccommodationApiDto.Body body = response.getResponse().getBody();
            if (body == null || body.getItems() == null || body.getItems().getItem() == null) {
                log.warn("[데이터 없음] 페이지: {}", pageNo);
                break;
            }

            List<AccommodationApiDto.Item> currentPageItems = body.getItems().getItem();
            allItems.addAll(currentPageItems);
            log.info("[수집 완료] 페이지: {}, 수집 개수: {}, 누적: {}",
                    pageNo, currentPageItems.size(), allItems.size());

            if (currentPageItems.size() < numOfRows) {
                hasMoreData = false;
                log.info("[수집 종료] 전체 수집 완료");
            } else {
                pageNo++;
            }
        }

        return allItems;
    }

    // 특정 페이지 데이터 요청
    private AccommodationApiDto fetchPage(int pageNo, int numOfRows) {
        try {
            // 1. URL 문자열을 직접 결합 (이게 가장 확실하고 이중 인코딩을 방지합니다)
            String fullUrl = baseUrl + accommodationUrl
                    + "?serviceKey=" + serviceKey
                    + "&pageNo=" + pageNo
                    + "&numOfRows=" + numOfRows
                    + "&type=json";

            log.info("[숙박 API 요청 주소] {}", fullUrl);

            return webClient.get()
                    .uri(fullUrl) // 조립된 전체 URL을 그대로 사용
                    .retrieve()
                    .bodyToMono(AccommodationApiDto.class)
                    .doOnError(e -> log.error("[숙박 파싱 에러 상세] 메시지: {}, 원인: {}", e.getMessage(), e.toString()))
                    .retryWhen(Retry.fixedDelay(3, Duration.ofSeconds(1))
                            .filter(throwable -> throwable instanceof WebClientResponseException)
                    )
                    .onErrorResume(error -> {
                        log.error("[API 호출 실패] 페이지: {}, 에러: {}", pageNo, error.getMessage());
                        return Mono.empty();
                    })
                    .block();

        } catch (Exception e) {
            log.error("[예외 발생] 페이지: {}, 에러: {}", pageNo, e.getMessage(), e);
            throw new RuntimeException("API 호출 중 예외 발생", e);
        }
    }
}