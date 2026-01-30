package com.goldencity.batch.job.accommodation;

import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// ========================================
// 숙박 배치 스케줄러
// ========================================
// 실행 시간: 일요일 새벽 3시 20분
// (식당 배치 후 10분 뒤에 실행)
//
// 왜 10분 간격?
// - 각 배치가 동시에 실행되면 외부 API 서버에 부담
// - 시간 차를 두어 안정적인 데이터 수집
// - 한 배치가 실패해도 다른 배치는 정상 실행
// ========================================
@Component
public class AccommodationSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(AccommodationSyncScheduler.class);

    private final AccommodationSyncJob accommodationSyncJob;
    private final BatchExecutionLogRepository batchLogRepository;
    private final NotificationService notificationService;

    @Value("${batch.retry.max-attempts}")
    private int maxRetryAttempts;

    @Value("${batch.retry.interval-minutes}")
    private long retryIntervalMinutes;

    @Value("${batch.schedule.accommodation.enabled}")
    private boolean scheduleEnabled;

    public AccommodationSyncScheduler(
            AccommodationSyncJob accommodationSyncJob,
            BatchExecutionLogRepository batchLogRepository,
            NotificationService notificationService
    ) {
        this.accommodationSyncJob = accommodationSyncJob;
        this.batchLogRepository = batchLogRepository;
        this.notificationService = notificationService;
    }

    // ========================================
    // 정기 배치 실행: 일요일 새벽 3시 20분
    // ========================================
    @Scheduled(cron = "${batch.schedule.accommodation.cron}")
    public void scheduledSync() {
        if (!scheduleEnabled) {
            log.info("[스케줄 비활성화] 배치 실행 생략");
            return;
        }

        log.info("========================================");
        log.info("[정기 배치 시작] 숙박 데이터 동기화");
        log.info("실행 시간: 일요일 새벽 3시 20분");
        log.info("========================================");

        executeBatchWithRetry();
    }

    // ========================================
    // 배치 실행 + 재시도 로직
    // ========================================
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

                accommodationSyncJob.execute();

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

                lastLog = batchLogRepository.findTopByJobNameOrderByStartTimeDesc("ACCOMMODATION_SYNC")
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

    // ========================================
    // 수동 실행 메서드
    // ========================================
    public void manualSync() {
        log.info("========================================");
        log.info("[수동 배치 시작] 관리자 요청");
        log.info("========================================");

        try {
            accommodationSyncJob.execute();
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