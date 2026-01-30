package com.goldencity.batch.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

// ========================================
// 배치 메타 DB 분리 설정
// ========================================
// 피드백: "성공 실패 등 메타db분리"
//
// 메인 DB: 비즈니스 데이터 (tour_spots 등)
// 메타 DB: 배치 실행 이력 (batch_job_execution 등)
//
// 분리 이유:
// 1. 배치 메타 테이블 증가로 인한 메인 DB 부담 감소
// 2. 배치 장애 시 메인 서비스 영향 최소화
// 3. 배치 이력 조회 성능 향상
// ========================================
@Configuration
public class BatchMetaDataSourceConfig {

    @Value("${spring.datasource.url}")
    private String mainDbUrl;

    @Value("${spring.datasource.username}")
    private String mainDbUsername;

    @Value("${spring.datasource.password}")
    private String mainDbPassword;

    // ========================================
    // 메인 DataSource (비즈니스 데이터)
    // ========================================
    @Primary
    @Bean(name = "dataSource")
    public DataSource dataSource() {
        return DataSourceBuilder.create()
                .url(mainDbUrl)
                .username(mainDbUsername)
                .password(mainDbPassword)
                .type(HikariDataSource.class)
                .build();
    }

    // ========================================
    // 배치 메타 DataSource
    // ========================================
    // 같은 MySQL 서버, 다른 스키마 사용
    // goldencity_batch_meta 스키마에 메타 테이블 저장
    // ========================================
    @Bean(name = "batchMetaDataSource")
    public DataSource batchMetaDataSource() {
        // 메인 DB URL에서 스키마명 교체
        String metaDbUrl = mainDbUrl.replace("goldencity", "goldencity_batch_meta");

        return DataSourceBuilder.create()
                .url(metaDbUrl)
                .username(mainDbUsername)
                .password(mainDbPassword)
                .type(HikariDataSource.class)
                .build();
    }
}