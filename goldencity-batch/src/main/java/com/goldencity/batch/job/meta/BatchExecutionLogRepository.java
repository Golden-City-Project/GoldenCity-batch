package com.goldencity.batch.job.meta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

// 배치 실행 로그 Repository
@Repository
public interface BatchExecutionLogRepository extends JpaRepository<BatchExecutionLog, Long> {

    // 특정 작업의 가장 최근 로그 조회
    Optional<BatchExecutionLog> findTopByJobNameOrderByStartTimeDesc(String jobName);
}