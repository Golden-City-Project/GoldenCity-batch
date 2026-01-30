package com.goldencity.batch.job.tourspot;

import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// ========================================
// 관광지 배치 스케줄러
// ========================================
// 역할: 배치 작업을 자동으로 실행하고 실패 시 재시도
//
// 주요 기능:
// 1. 정기 실행: 매주 일요일 새벽 3시 자동 실행
// 2. 재시도: 실패 시 1시간 간격으로 최대 10번 재시도
// 3. 알림: 최종 실패 시 Slack으로 알림 발송
// 4. 수동 실행: 관리자가 수동으로 배치 실행 가능
//
// 왜 이렇게 만들었나?
// - 새벽 시간대: 사용자가 적고 외부 API 부하가 적음
// - 재시도: 일시적인 네트워크 장애 대응
// - 알림: 담당자가 문제를 빠르게 인지
// ========================================
@Component
public class TourSpotSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(TourSpotSyncScheduler.class);

    // 실제 배치 작업 수행
    private final TourSpotSyncJob tourSpotSyncJob;

    // 배치 실행 로그 조회 (알림용)
    private final BatchExecutionLogRepository batchLogRepository;

    // Slack 알림 발송
    private final NotificationService notificationService;

    // 최대 재시도 횟수 (application.yml에서 설정)
    @Value("${batch.retry.max-attempts}")
    private int maxRetryAttempts;

    // 재시도 간격 (분 단위)
    @Value("${batch.retry.interval-minutes}")
    private long retryIntervalMinutes;

    // 스케줄 활성화 여부
    @Value("${batch.schedule.tourspot.enabled}")
    private boolean scheduleEnabled;

    public TourSpotSyncScheduler(
            TourSpotSyncJob tourSpotSyncJob,
            BatchExecutionLogRepository batchLogRepository,
            NotificationService notificationService
    ) {
        this.tourSpotSyncJob = tourSpotSyncJob;
        this.batchLogRepository = batchLogRepository;
        this.notificationService = notificationService;
    }

    // ========================================
    // 정기 배치 실행: 일요일 새벽 3시
    // ========================================
    // @Scheduled: Spring이 자동으로 실행해주는 어노테이션
    //
    // cron 표현식: "0 0 3 ? * SUN"
    // - 0: 0초
    // - 0: 0분
    // - 3: 3시
    // - ?: 일(무시, 요일을 우선)
    // - *: 매월
    // - SUN: 일요일
    //
    // 즉, "매주 일요일 오전 3시 정각"에 실행
    //
    // 왜 일요일 새벽?
    // - 관광지 정보는 자주 바뀌지 않아서 주 1회면 충분
    // - 새벽 시간은 사용자가 적고 서버 부하가 낮음
    // ========================================
    @Scheduled(cron = "${batch.schedule.tourspot.cron}")
    public void scheduledSync() {
        // 스케줄이 비활성화되어 있으면 실행 안함
        if (!scheduleEnabled) {
            log.info("[스케줄 비활성화] 배치 실행 생략");
            return;
        }

        log.info("========================================");
        log.info("[정기 배치 시작] 관광지 데이터 동기화");
        log.info("실행 시간: 일요일 새벽 3시");
        log.info("========================================");

        // 재시도 로직 포함된 배치 실행
        executeBatchWithRetry();
    }

    // ========================================
    // 배치 실행 + 재시도 로직
    // ========================================
    // 목적: 일시적인 장애(네트워크 끊김 등)에도 자동 복구
    //
    // 재시도 정책:
    // - 최대 10번 재시도 (설정 가능)
    // - 재시도 간격: 1시간 (설정 가능)
    // - 최종 실패 시: Slack 알림 발송
    //
    // 왜 1시간 간격?
    // - 외부 API 서버가 복구될 시간을 줌
    // - 너무 빠르면 서버에 부담
    // - 10번 x 1시간 = 10시간 안에는 해결되거나 알림 발송
    // ========================================
    private void executeBatchWithRetry() {
        int attempt = 0;  // 현재 시도 횟수
        boolean success = false;  // 성공 여부
        BatchExecutionLog lastLog = null;  // 마지막 실행 로그 (알림용)

        // 성공하거나 최대 재시도 횟수 도달할 때까지 반복
        while (attempt < maxRetryAttempts && !success) {
            attempt++;

            try {
                log.info("----------------------------------------");
                log.info("[시도 {}/{}] 배치 실행", attempt, maxRetryAttempts);
                log.info("----------------------------------------");

                // 배치 실행
                tourSpotSyncJob.execute();

                // 성공!
                success = true;
                log.info("========================================");
                log.info("[배치 성공] 시도 {}/{}", attempt, maxRetryAttempts);
                log.info("========================================");

                // 재시도 끝에 성공한 경우 알림 발송 (선택사항)
                if (attempt > 1) {
                    // 첫 시도에 성공하면 알림 안보냄
                    // 재시도 끝에 성공하면 "복구되었습니다" 알림
                    notificationService.sendSuccessAfterRetry(attempt);
                }

            } catch (Exception e) {
                log.error("----------------------------------------");
                log.error("[배치 실패] 시도 {}/{}", attempt, maxRetryAttempts);
                log.error("에러: {}", e.getMessage());
                log.error("----------------------------------------");

                // 실패 로그 조회 (알림 발송용)
                lastLog = batchLogRepository.findTopByJobNameOrderByStartTimeDesc("TOUR_SPOT_SYNC")
                        .orElse(null);

                // 마지막 시도가 아니면 재시도
                if (attempt < maxRetryAttempts) {
                    // 대기 시간 계산 (분 → 밀리초)
                    long waitMillis = retryIntervalMinutes * 60 * 1000;

                    log.warn("----------------------------------------");
                    log.warn("[재시도 대기] {}분 후 재시도", retryIntervalMinutes);
                    log.warn("----------------------------------------");

                    try {
                        // 지정된 시간만큼 대기
                        Thread.sleep(waitMillis);
                    } catch (InterruptedException ie) {
                        // 대기 중 인터럽트 발생 시
                        Thread.currentThread().interrupt();
                        log.error("[재시도 중단] 인터럽트 발생");
                        break;
                    }
                } else {
                    // ========================================
                    // 최종 실패: 모든 재시도가 실패함
                    // ========================================
                    // 10번 모두 실패했다는 것은 심각한 문제
                    // 가능한 원인:
                    // - 외부 API 서버 다운
                    // - API 키 만료
                    // - 네트워크 장애
                    // - DB 서버 문제
                    //
                    // 대응: Slack 알림 발송 → 담당자가 수동 확인 필요
                    // ========================================
                    log.error("========================================");
                    log.error("[최종 실패] 모든 재시도 실패");
                    log.error("총 시도 횟수: {}", maxRetryAttempts);
                    log.error("외부 API 상태 확인 필요!");
                    log.error("========================================");

                    // Slack 알림 발송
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
    // 언제 사용?
    // - 배치가 10번 재시도 모두 실패한 경우
    // - 담당자가 문제를 해결한 후 즉시 재실행하고 싶을 때
    // - 정기 스케줄을 기다리지 않고 바로 실행하고 싶을 때
    //
    // 어떻게 사용?
    // - BatchAdminController에서 이 메서드 호출
    // - API 엔드포인트: POST /admin/batch/manual
    // ========================================
    public void manualSync() {
        log.info("========================================");
        log.info("[수동 배치 시작] 관리자 요청");
        log.info("========================================");

        try {
            // 배치 실행 (재시도 없이 1번만)
            tourSpotSyncJob.execute();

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