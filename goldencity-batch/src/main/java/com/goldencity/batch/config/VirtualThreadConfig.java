package com.goldencity.batch.config;

import org.springframework.context.annotation.Configuration;

// ========================================
// Virtual Thread 설정
// ========================================
// 피드백: "버추얼 스레드를 쓸거니까 batchTaskExecutor 빈 등록"
//
// Virtual Thread란?
// - Java 21의 경량 스레드
// - OS 스레드보다 훨씬 가벼움
// - 수만 개 동시 실행 가능
//
// 배치에서의 장점:
// - 외부 API 호출 대기 시간 효율적 처리
// - 적은 리소스로 많은 작업 처리
// - AWS 프리티어에 최적
//
// 활성화 방법:
// 1. application.yml: spring.threads.virtual.enabled: true
// 2. BatchConfig에서 TaskExecutor 빈 등록
// ========================================
@Configuration
public class VirtualThreadConfig {
    // BatchConfig에서 batchTaskExecutor 빈으로 구현됨
}