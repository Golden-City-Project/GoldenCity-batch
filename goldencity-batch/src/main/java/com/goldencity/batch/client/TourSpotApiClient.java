package com.goldencity.batch.client;

import com.goldencity.batch.client.dto.TourSpotApiDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.DefaultUriBuilderFactory;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// 관광지 API 클라이언트
@Component
public class TourSpotApiClient {

    private static final Logger log = LoggerFactory.getLogger(TourSpotApiClient.class);

    private final WebClient webClient;
    private final String serviceKey;
    private final String baseUrl;
    private final String tourspotUrl;

    public TourSpotApiClient(
            WebClient webClient, // 외부에서 주입받은 기본 WebClient
            @Value("${api.gyeongju.service-key}") String serviceKey,
            @Value("${api.gyeongju.base-url}") String baseUrl,
            @Value("${api.gyeongju.tourspot.url}") String tourspotUrl
    ) {
        // 1. 인코딩을 하지 않도록 설정하는 팩토리 생성
        DefaultUriBuilderFactory factory = new DefaultUriBuilderFactory();
        factory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.NONE);

        // 2. 주입받은 webClient를 변형(mutate)해서 인코딩 설정을 덮어씌움
        this.webClient = webClient.mutate()
                .uriBuilderFactory(factory)
                .build();

        this.serviceKey = serviceKey;
        this.baseUrl = baseUrl;
        this.tourspotUrl = tourspotUrl;
    }

    // 전체 관광지 데이터 수집
    public List<TourSpotApiDto.Item> fetchAllTourSpots() {
        List<TourSpotApiDto.Item> allItems = new ArrayList<>();
        int pageNo = 1;
        int numOfRows = 100;
        boolean hasMoreData = true;

        while (hasMoreData) {
            log.info("[관광지 API 호출] 페이지: {}, 요청 개수: {}", pageNo, numOfRows);

            TourSpotApiDto response = fetchPage(pageNo, numOfRows);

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

            TourSpotApiDto.Body body = response.getResponse().getBody();
            if (body == null || body.getItems() == null || body.getItems().getItem() == null) {
                log.warn("[데이터 없음] 페이지: {}", pageNo);
                break;
            }

            List<TourSpotApiDto.Item> currentPageItems = body.getItems().getItem();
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
    // uri빌더가 서비스키를 한번 더 인코딩해버려서 문자열 결합방식으로 바꿈.
    private TourSpotApiDto fetchPage(int pageNo, int numOfRows) {
        try {
            // 1. URL 문자열을 직접 결합 (가장 확실함)
            String fullUrl = baseUrl + tourspotUrl
                    + "?serviceKey=" + serviceKey
                    + "&pageNo=" + pageNo
                    + "&numOfRows=" + numOfRows
                    + "&type=json";

            log.info("[API 요청 주소] {}", fullUrl);

            return webClient.get()
                    .uri(fullUrl) // 조립된 전체 URL을 그대로 사용
                    .retrieve()
                    .bodyToMono(TourSpotApiDto.class)
//                    // 아래 한 줄을 추가해서 파싱 실패의 "진짜 이유"를 로그로 봅니다.
//                    .doOnError(e -> log.error("[파싱 실패 원인 상세] {}", e.getMessage(), e))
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