package com.goldencity.batch.client;

import com.goldencity.batch.client.dto.RestaurantApiDto;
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

// 식당 API 클라이언트
@Component
public class RestaurantApiClient {

    private static final Logger log = LoggerFactory.getLogger(RestaurantApiClient.class);

    private final WebClient webClient;
    private final String serviceKey;
    private final String baseUrl;
    private final String menuUrl;
    private final String hotplaceUrl;

    public RestaurantApiClient(
            WebClient webClient,
            @Value("${api.gyeongju.service-key}") String serviceKey,
            @Value("${api.gyeongju.base-url}") String baseUrl,
            @Value("${api.gyeongju.restaurant.menu-url}") String menuUrl,
            @Value("${api.gyeongju.restaurant.hotplace-url}") String hotplaceUrl
    ) {
        // 인코딩 방지 설정
        DefaultUriBuilderFactory factory = new DefaultUriBuilderFactory();
        factory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.NONE);

        this.webClient = webClient.mutate().uriBuilderFactory(factory).build();
        this.serviceKey = serviceKey;
        this.baseUrl = baseUrl;
        this.menuUrl = menuUrl;
        this.hotplaceUrl = hotplaceUrl;
    }

    // 메뉴별 음식점 데이터 수집
    public List<RestaurantApiDto.Item> fetchMenuRestaurants() {
        log.info("[메뉴별 음식점 API 호출 시작]");
        return fetchAllData(menuUrl, "메뉴별 음식점");
    }

    // 먹거리 핫플레이스 데이터 수집
    public List<RestaurantApiDto.Item> fetchHotplaceRestaurants() {
        log.info("[먹거리 핫플레이스 API 호출 시작]");
        return fetchAllData(hotplaceUrl, "먹거리 핫플레이스");
    }

    // 공통 데이터 수집 로직
    private List<RestaurantApiDto.Item> fetchAllData(String url, String dataType) {
        List<RestaurantApiDto.Item> allItems = new ArrayList<>();
        int pageNo = 1;
        int numOfRows = 100;
        boolean hasMoreData = true;

        while (hasMoreData) {
            log.info("[{} API 호출] 페이지: {}, 요청 개수: {}", dataType, pageNo, numOfRows);

            RestaurantApiDto response = fetchPage(url, pageNo, numOfRows);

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

            RestaurantApiDto.Body body = response.getResponse().getBody();
            if (body == null || body.getItems() == null || body.getItems().getItem() == null) {
                log.warn("[데이터 없음] 페이지: {}", pageNo);
                break;
            }

            List<RestaurantApiDto.Item> currentPageItems = body.getItems().getItem();
            allItems.addAll(currentPageItems);
            log.info("[{} 수집 완료] 페이지: {}, 수집 개수: {}, 누적: {}",
                    dataType, pageNo, currentPageItems.size(), allItems.size());

            if (currentPageItems.size() < numOfRows) {
                hasMoreData = false;
                log.info("[{} 수집 종료] 전체 수집 완료", dataType);
            } else {
                pageNo++;
            }
        }

        return allItems;
    }

    // 특정 페이지 데이터 요청
    private RestaurantApiDto fetchPage(String url, int pageNo, int numOfRows) {
        try {
            // 1. URL 문자열 직접 결합
            String fullUrl = baseUrl + url
                    + "?serviceKey=" + serviceKey
                    + "&pageNo=" + pageNo
                    + "&numOfRows=" + numOfRows
                    + "&type=json";

            log.info("[맛집 API 요청 주소] {}", fullUrl);

            return webClient.get()
                    .uri(fullUrl)
                    .retrieve()
                    .bodyToMono(RestaurantApiDto.class)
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