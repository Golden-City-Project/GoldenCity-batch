package com.goldencity.batch.job.restaurant;

import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// ========================================
// 식당 배치 스케줄러
// ========================================
// 실행 시간: 일요일 새벽 3시 10분
// (관광지 배치 후 10분 뒤에 실행)
// ========================================
@Component
public class RestaurantSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(RestaurantSyncScheduler.class);

    private final RestaurantSyncJob restaurantSyncJob;
    private final BatchExecutionLogRepository batchLogRepository;
    private final NotificationService notificationService;

    @Value("${batch.retry.max-attempts}")
    private int maxRetryAttempts;

    @Value("${batch.retry.interval-minutes}")
    private long retryIntervalMinutes;

    @Value("${batch.schedule.restaurant.enabled}")
    private boolean scheduleEnabled;

    public RestaurantSyncScheduler(
            RestaurantSyncJob restaurantSyncJob,
            BatchExecutionLogRepository batchLogRepository,
            NotificationService notificationService
    ) {
        this.restaurantSyncJob = restaurantSyncJob;
        this.batchLogRepository = batchLogRepository;
        this.notificationService = notificationService;
    }

    // 일요일 새벽 3시 10분 실행
    @Scheduled(cron = "${batch.schedule.restaurant.cron}")
    public void scheduledSync() {
        if (!scheduleEnabled) {
            log.info("[스케줄 비활성화] 배치 실행 생략");
            return;
        }

        log.info("========================================");
        log.info("[정기 배치 시작] 식당 데이터 동기화");
        log.info("실행 시간: 일요일 새벽 3시 10분");
        log.info("========================================");

        executeBatchWithRetry();
    }

    private void executeBatchWithRetry() {
        int attempt = 0;
        boolean success = false;
        BatchExecutionLog lastLog = null;

        while (attempt < maxRetryAttempts && !success) {
            attempt++;

            try {
                log.info("----------------------------------------");
                log.info("[시도 {}/{}] 배치 실행", attempt, maxRetryAttempts);
                log.info("----------------------------------------");

                restaurantSyncJob.execute();

                success = true;
                log.info("========================================");
                log.info("[배치 성공] 시도 {}/{}", attempt, maxRetryAttempts);
                log.info("========================================");

                if (attempt > 1) {
                    notificationService.sendSuccessAfterRetry(attempt);
                }

            } catch (Exception e) {
                log.error("----------------------------------------");
                log.error("[배치 실패] 시도 {}/{}", attempt, maxRetryAttempts);
                log.error("에러: {}", e.getMessage());
                log.error("----------------------------------------");

                lastLog = batchLogRepository.findTopByJobNameOrderByStartTimeDesc("RESTAURANT_SYNC")
                        .orElse(null);

                if (attempt < maxRetryAttempts) {
                    long waitMillis = retryIntervalMinutes * 60 * 1000;

                    log.warn("----------------------------------------");
                    log.warn("[재시도 대기] {}분 후 재시도", retryIntervalMinutes);
                    log.warn("----------------------------------------");

                    try {
                        Thread.sleep(waitMillis);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        log.error("[재시도 중단] 인터럽트 발생");
                        break;
                    }
                } else {
                    log.error("========================================");
                    log.error("[최종 실패] 모든 재시도 실패");
                    log.error("총 시도 횟수: {}", maxRetryAttempts);
                    log.error("========================================");

                    if (lastLog != null) {
                        notificationService.sendFailureNotification(lastLog, maxRetryAttempts);
                    }
                }
            }
        }
    }

    public void manualSync() {
        log.info("========================================");
        log.info("[수동 배치 시작] 관리자 요청");
        log.info("========================================");

        try {
            restaurantSyncJob.execute();
            log.info("========================================");
            log.info("[수동 배치 성공]");
            log.info("========================================");
        } catch (Exception e) {
            log.error("========================================");
            log.error("[수동 배치 실패] 에러: {}", e.getMessage());
            log.error("========================================");
            throw e;
        }
    }
}