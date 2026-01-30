package com.goldencity.batch.job.meta;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// ========================================
// 배치 실행 로그 Entity
// ========================================
// Spring Batch의 기본 메타 테이블과 별도로
// 우리만의 배치 로그 저장
//
// 용도:
// 1. 배치 성공/실패 추적
// 2. 알림 발송 여부 관리
// 3. API 서버에서 배치 상태 조회
// ========================================
@Entity
@Table(name = "batch_execution_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BatchExecutionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String jobName;

    @Column(nullable = false)
    private LocalDateTime startTime;

    private LocalDateTime endTime;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "record_count")
    private Integer recordCount;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "retry_count")
    private Integer retryCount;

    @Column(name = "notification_sent")
    private Boolean notificationSent;

    // 정적 팩토리 메서드: 배치 시작
    public static BatchExecutionLog start(String jobName) {
        BatchExecutionLog log = new BatchExecutionLog();
        log.jobName = jobName;
        log.startTime = LocalDateTime.now();
        log.status = "RUNNING";
        log.retryCount = 0;
        log.notificationSent = false;
        return log;
    }

    // 배치 성공 처리
    public void markSuccess(int recordCount) {
        this.endTime = LocalDateTime.now();
        this.status = "SUCCESS";
        this.recordCount = recordCount;
    }

    // 배치 실패 처리
    public void markFailed(String errorMessage) {
        this.endTime = LocalDateTime.now();
        this.status = "FAILED";
        this.errorMessage = errorMessage;
    }

    // 재시도 횟수 증가
    public void incrementRetryCount() {
        this.retryCount++;
    }

    // 알림 발송 완료 표시
    public void markNotificationSent() {
        this.notificationSent = true;
    }
}