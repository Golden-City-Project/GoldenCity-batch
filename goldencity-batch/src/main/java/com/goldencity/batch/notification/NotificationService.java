package com.goldencity.batch.notification;

import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.slack.api.Slack;
import com.slack.api.webhook.Payload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

// ========================================
// 배치 알림 서비스
// ========================================
// 역할: 배치 실패 시 Slack으로 알림 발송
//
// 왜 Slack?
// - 요구사항: "간편하게 문자로 오도록"
// - Slack은 무료이고 설정이 간단함
// - Webhook URL만 있으면 바로 알림 가능
// - 모바일 앱으로 즉시 확인 가능
//
// Slack Webhook 설정 방법:
// 1. Slack 워크스페이스 생성
// 2. Incoming Webhook 앱 추가
// 3. Webhook URL 발급 받기
// 4. Vault에 SLACK_WEBHOOK_URL로 저장
// ========================================
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BatchExecutionLogRepository batchLogRepository;
    private final Slack slack;

    // 알림 활성화 여부 (application.yml)
    @Value("${batch.notification.enabled}")
    private boolean notificationEnabled;

    // Slack Webhook URL (Vault에서 가져옴)
    @Value("${batch.notification.slack-webhook-url}")
    private String slackWebhookUrl;

    public NotificationService(BatchExecutionLogRepository batchLogRepository) {
        this.batchLogRepository = batchLogRepository;
        this.slack = Slack.getInstance();
    }

    // ========================================
    // 배치 최종 실패 알림
    // ========================================
    // 언제 호출?
    // - 배치가 10번 재시도 모두 실패했을 때
    //
    // 알림 내용:
    // - 배치 작업명
    // - 실행 시간
    // - 에러 메시지
    // - 조치 필요 사항
    // ========================================
    public void sendFailureNotification(BatchExecutionLog log, int totalAttempts) {
        // 알림 비활성화 상태면 건너뜀
        if (!notificationEnabled || slackWebhookUrl == null || slackWebhookUrl.isEmpty()) {
            this.log.warn("[알림 비활성화] Slack 알림 전송 생략");
            return;
        }

        // 중복 알림 방지 (같은 실패에 대해 여러 번 보내지 않음)
        if (Boolean.TRUE.equals(log.getNotificationSent())) {
            this.log.info("[알림 이미 발송됨] 중복 알림 방지");
            return;
        }

        try {
            // Slack 메시지 구성
            String message = buildFailureMessage(log, totalAttempts);

            // Slack Webhook 호출
            Payload payload = Payload.builder()
                    .text(message)
                    .build();

            slack.send(slackWebhookUrl, payload);

            // 알림 발송 완료 표시 (중복 방지용)
            log.markNotificationSent();
            batchLogRepository.save(log);

            this.log.info("[알림 발송 완료] Slack 메시지 전송 성공");

        } catch (Exception e) {
            this.log.error("[알림 발송 실패] 에러: {}", e.getMessage(), e);
        }
    }

    // ========================================
    // 재시도 끝 성공 알림
    // ========================================
    // 언제 호출?
    // - 첫 시도는 실패했지만 재시도 끝에 성공했을 때
    //
    // 예시:
    // - 1차 시도: 실패 (네트워크 장애)
    // - 2차 시도: 성공 → 이 알림 발송
    //
    // 목적:
    // - 담당자에게 "문제가 해결되었습니다" 알림
    // ========================================
    public void sendSuccessAfterRetry(int attempts) {
        if (!notificationEnabled || slackWebhookUrl == null || slackWebhookUrl.isEmpty()) {
            return;
        }

        try {
            String message = String.format(
                    "✅ *[GoldenCity 배치 성공]*\n" +
                            "재시도 끝에 배치가 성공했습니다.\n" +
                            "• 총 시도 횟수: %d회\n" +
                            "• 상태: 정상 복구",
                    attempts
            );

            Payload payload = Payload.builder()
                    .text(message)
                    .build();

            slack.send(slackWebhookUrl, payload);

            log.info("[성공 알림 발송] 재시도 후 성공");

        } catch (Exception e) {
            log.error("[성공 알림 실패] 에러: {}", e.getMessage());
        }
    }

    // ========================================
    // 실패 메시지 구성
    // ========================================
    // Slack 메시지 형식:
    // - Markdown 문법 사용 (*굵게*, _기울임_)
    // - 구조화된 정보 제공
    // - 조치 필요 사항 명시
    // ========================================
    private String buildFailureMessage(BatchExecutionLog log, int totalAttempts) {
        StringBuilder message = new StringBuilder();

        // 제목
        message.append("⚠️ *[GoldenCity 배치 실패 알림]*\n\n");
        message.append("배치 작업이 최종 실패했습니다.\n\n");

        // 배치 정보
        message.append("*배치 정보*\n");
        message.append(String.format("• 작업명: %s\n", log.getJobName()));
        message.append(String.format("• 시작 시간: %s\n", log.getStartTime().format(DATE_FORMATTER)));
        message.append(String.format("• 종료 시간: %s\n", log.getEndTime().format(DATE_FORMATTER)));
        message.append(String.format("• 총 재시도: %d회\n\n", totalAttempts));

        // 에러 정보
        message.append("*에러 정보*\n");
        String errorMsg = log.getErrorMessage();
        // 에러 메시지가 너무 길면 200자로 자르기
        if (errorMsg != null && errorMsg.length() > 200) {
            errorMsg = errorMsg.substring(0, 200) + "...";
        }
        message.append(String.format("• 에러: %s\n\n", errorMsg));

        // 조치 필요 사항
        message.append("*조치 필요 사항*\n");
        message.append("1. 외부 API 상태 확인 (공공데이터포털)\n");
        message.append("2. API 키 유효성 확인\n");
        message.append("3. 네트워크 연결 확인\n");
        message.append("4. 배치 서버 로그 확인\n");
        message.append("5. 수동 배치 재실행 고려\n\n");

        message.append("🚨 *즉시 확인이 필요합니다!*");

        return message.toString();
    }
}