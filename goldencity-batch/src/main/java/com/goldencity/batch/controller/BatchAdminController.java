package com.goldencity.batch.controller;

import com.goldencity.batch.job.accommodation.AccommodationSyncScheduler;
import com.goldencity.batch.job.restaurant.RestaurantSyncScheduler;
import com.goldencity.batch.job.tourspot.TourSpotSyncScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

// ========================================
// 관리자 전용 배치 API
// ========================================
// 역할: 관리자가 수동으로 배치를 실행할 수 있게 함
//
// 사용 시나리오:
// 1. 정기 배치가 10번 재시도 모두 실패
// 2. Slack 알림 받음
// 3. 담당자가 문제 확인 및 해결 (예: 외부 API 복구 확인)
// 4. 이 API 호출하여 즉시 배치 재실행
// 5. 다음 일요일을 기다리지 않고 바로 데이터 업데이트
//
// 보안:
// - 실제 운영 환경에서는 인증/인가 필요
// - 예: Spring Security + JWT
// - 지금은 개발 단계라 생략
// ========================================
@RestController
@RequestMapping("/admin/batch")
public class BatchAdminController {

    private static final Logger log = LoggerFactory.getLogger(BatchAdminController.class);

    private final TourSpotSyncScheduler tourSpotScheduler;
    private final RestaurantSyncScheduler restaurantScheduler;
    private final AccommodationSyncScheduler accommodationScheduler;

    public BatchAdminController(
            TourSpotSyncScheduler tourSpotScheduler,
            RestaurantSyncScheduler restaurantScheduler,
            AccommodationSyncScheduler accommodationScheduler
    ) {
        this.tourSpotScheduler = tourSpotScheduler;
        this.restaurantScheduler = restaurantScheduler;
        this.accommodationScheduler = accommodationScheduler;

    }

    // ========================================
    // 관광지 배치 수동 실행
    // ========================================
    // 사용법: POST http://localhost:8081/admin/batch/tourspot
    // ========================================
    @PostMapping("/tourspot")
    public ResponseEntity<Map<String, Object>> executeTourSpotBatch() {
        log.info("[관리자 요청] 관광지 배치 수동 실행");
        return executeBatch("관광지", () -> tourSpotScheduler.manualSync());
    }

    // ========================================
    // 식당 배치 수동 실행
    // ========================================
    @PostMapping("/restaurant")
    public ResponseEntity<Map<String, Object>> executeRestaurantBatch() {
        log.info("[관리자 요청] 식당 배치 수동 실행");
        return executeBatch("식당", () -> restaurantScheduler.manualSync());
    }

    // ========================================
    // 숙박 배치 수동 실행
    // ========================================
    @PostMapping("/accommodation")
    public ResponseEntity<Map<String, Object>> executeAccommodationBatch() {
        log.info("[관리자 요청] 숙박 배치 수동 실행");
        return executeBatch("숙박", () -> accommodationScheduler.manualSync());
    }


    // ========================================
    // 전체 배치 수동 실행
    // ========================================
    // 4개 배치를 순차적으로 모두 실행
    // 주의: 시간이 오래 걸릴 수 있음 (10~20분)
    // ========================================
    @PostMapping("/all")
    public ResponseEntity<Map<String, Object>> executeAllBatches() {
        log.info("[관리자 요청] 전체 배치 수동 실행");

        Map<String, Object> response = new HashMap<>();
        Map<String, String> results = new HashMap<>();

        try {
            // 관광지
            try {
                tourSpotScheduler.manualSync();
                results.put("관광지", "성공");
            } catch (Exception e) {
                results.put("관광지", "실패: " + e.getMessage());
            }

            // 식당
            try {
                restaurantScheduler.manualSync();
                results.put("식당", "성공");
            } catch (Exception e) {
                results.put("식당", "실패: " + e.getMessage());
            }

            // 숙박
            try {
                accommodationScheduler.manualSync();
                results.put("숙박", "성공");
            } catch (Exception e) {
                results.put("숙박", "실패: " + e.getMessage());
            }

            response.put("success", true);
            response.put("message", "전체 배치 실행 완료");
            response.put("results", results);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "전체 배치 실행 중 오류 발생");
            response.put("error", e.getMessage());

            return ResponseEntity.status(500).body(response);
        }
    }

    // ========================================
    // 배치 상태 조회
    // ========================================
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getBatchStatus() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "배치 서버 실행 중");
        response.put("scheduler", "활성화");
        response.put("port", 8081);
        return ResponseEntity.ok(response);
    }

    // ========================================
    // 공통 배치 실행 로직
    // ========================================
    // Runnable: 매개변수 없고 반환값 없는 함수형 인터페이스
    // 람다 표현식으로 간단하게 배치 실행 가능
    // ========================================
    private ResponseEntity<Map<String, Object>> executeBatch(String batchName, Runnable batchTask) {
        Map<String, Object> response = new HashMap<>();

        try {
            batchTask.run();

            response.put("success", true);
            response.put("message", batchName + " 배치 실행 성공");

            log.info("[수동 배치 성공] {}", batchName);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", batchName + " 배치 실행 실패");
            response.put("error", e.getMessage());

            log.error("[수동 배치 실패] {}: {}", batchName, e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }
}