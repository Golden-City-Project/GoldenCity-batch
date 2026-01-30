package com.goldencity.batch.job.restaurant;

import com.goldencity.batch.client.RestaurantApiClient;
import com.goldencity.batch.client.adapter.RestaurantAdapter;
import com.goldencity.batch.client.dto.RestaurantApiDto;
import com.goldencity.batch.domain.restaurant.entity.Restaurant;
import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.repository.RestaurantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate; // 추가
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

// ========================================
// 식당 데이터 동기화 배치 Job
// ========================================
// 특이점: 2개의 API를 호출해야 함
// 1. 메뉴별 음식점 API (한식/중식/일식/양식)
// 2. 먹거리 핫플레이스 API (황리단길/숲머리음식단지/디저트/전망좋은카페)
//
// 두 API의 데이터를 합쳐서 restaurants 테이블에 저장
// 구분: restaurant_type 컬럼으로 MENU vs HOTPLACE 구분
// ========================================
@Component
public class RestaurantSyncJob {

    private static final Logger log = LoggerFactory.getLogger(RestaurantSyncJob.class);
    private static final String JOB_NAME = "RESTAURANT_SYNC";

    private final RestaurantApiClient apiClient;
    private final RestaurantAdapter adapter;
    private final RestaurantRepository restaurantRepository;
    private final BatchExecutionLogRepository batchLogRepository;

    // Redis 캐시 삭제용 추가
    private final StringRedisTemplate redisTemplate;

    public RestaurantSyncJob(
            RestaurantApiClient apiClient,
            RestaurantAdapter adapter,
            RestaurantRepository restaurantRepository,
            BatchExecutionLogRepository batchLogRepository,
            StringRedisTemplate redisTemplate // 추가
    ) {
        this.apiClient = apiClient;
        this.adapter = adapter;
        this.restaurantRepository = restaurantRepository;
        this.batchLogRepository = batchLogRepository;
        this.redisTemplate = redisTemplate; // 추가
    }

    @Transactional
    public void execute() {
        BatchExecutionLog batchLog = BatchExecutionLog.start(JOB_NAME);
        batchLog = batchLogRepository.save(batchLog);

        try {
            log.info("========================================");
            log.info("[배치 시작] 식당 데이터 동기화");
            log.info("========================================");

            // ========================================
            // 1단계: 메뉴별 음식점 데이터 수집
            // ========================================
            log.info("[1-1단계] 메뉴별 음식점 API 호출 시작");
            List<RestaurantApiDto.Item> menuItems = apiClient.fetchMenuRestaurants();
            log.info("[1-1단계 완료] 메뉴별 음식점 수집: {}건", menuItems.size());

            // ========================================
            // 1단계: 먹거리 핫플레이스 데이터 수집
            // ========================================
            log.info("[1-2단계] 먹거리 핫플레이스 API 호출 시작");
            List<RestaurantApiDto.Item> hotplaceItems = apiClient.fetchHotplaceRestaurants();
            log.info("[1-2단계 완료] 먹거리 핫플레이스 수집: {}건", hotplaceItems.size());

            // ========================================
            // 2단계: 데이터 정규화 (어댑터 패턴)
            // ========================================
            // 메뉴별과 핫플레이스를 각각 변환한 후 합침
            log.info("[2단계] 데이터 정규화 시작");
            List<Restaurant> menuEntities = adapter.toMenuEntityList(menuItems);
            List<Restaurant> hotplaceEntities = adapter.toHotplaceEntityList(hotplaceItems);

            // 두 리스트 합치기
            List<Restaurant> allEntities = new ArrayList<>();
            allEntities.addAll(menuEntities);
            allEntities.addAll(hotplaceEntities);

            log.info("[2단계 완료] 메뉴별: {}건, 핫플레이스: {}건, 합계: {}건",
                    menuEntities.size(), hotplaceEntities.size(), allEntities.size());

            // ========================================
            // 3단계: 중복 제거
            // ========================================
            log.info("[3단계] 중복 제거 시작");
            List<Restaurant> uniqueEntities = removeDuplicates(allEntities);
            log.info("[3단계 완료] 중복 제거 후: {}건", uniqueEntities.size());
            log.info("[중복 통계] 제거된 중복: {}건", allEntities.size() - uniqueEntities.size());

            // ========================================
            // 4단계: 기존 데이터 삭제
            // ========================================
            log.info("[4단계] 기존 데이터 삭제 시작");
            restaurantRepository.deleteAllInBatch();
            restaurantRepository.flush();
            log.info("[4단계 완료] 기존 데이터 삭제 완료");

            // ========================================
            // 5단계: 새 데이터 저장
            // ========================================
            log.info("[5단계] 새 데이터 저장 시작");
            restaurantRepository.saveAll(uniqueEntities);
            restaurantRepository.flush();
            log.info("[5단계 완료] 새 데이터 저장: {}건", uniqueEntities.size());

            // ========================================
            // [추가] Redis 캐시 삭제 로직
            // ========================================
            clearCache();

            batchLog.markSuccess(uniqueEntities.size());
            batchLogRepository.save(batchLog);

            log.info("========================================");
            log.info("[배치 성공] 최종 저장: {}건", uniqueEntities.size());
            log.info("========================================");

        } catch (Exception e) {
            log.error("========================================");
            log.error("[배치 실패] 에러: {}", e.getMessage(), e);
            log.error("========================================");

            batchLog.markFailed(e.getMessage());
            batchLogRepository.save(batchLog);

            throw e;
        }
    }

    // ========================================
    // Redis 캐시 삭제 로직
    // ========================================
    private void clearCache() {
        try {
            Set<String> keys = redisTemplate.keys("restaurants*");
            keys.addAll(redisTemplate.keys("restaurant-detail*"));

            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.info("[Redis Sentinel] 식당 관련 캐시 {}건 삭제 완료 (데이터 동기화)", keys.size());
            }
        } catch (Exception e) {
            log.warn("[Redis Sentinel] 캐시 삭제 실패 (무시하고 진행): {}", e.getMessage());
        }
    }

    // 중복 제거: 이름 + 주소 기준
    private List<Restaurant> removeDuplicates(List<Restaurant> entities) {
        Map<String, Restaurant> uniqueMap = new LinkedHashMap<>();

        for (Restaurant entity : entities) {
            String key = generateDuplicateKey(entity);

            if (!uniqueMap.containsKey(key)) {
                uniqueMap.put(key, entity);
            } else {
                log.debug("[중복 제거] 이름: {}, 주소: {}",
                        entity.getName(), entity.getAddress());
            }
        }

        return new ArrayList<>(uniqueMap.values());
    }

    private String generateDuplicateKey(Restaurant entity) {
        String name = entity.getName() != null ?
                entity.getName().toLowerCase().replaceAll("\\s+", "") : "";
        String address = entity.getAddress() != null ?
                entity.getAddress().toLowerCase().replaceAll("\\s+", "") : "";
        return name + "|" + address;
    }
}