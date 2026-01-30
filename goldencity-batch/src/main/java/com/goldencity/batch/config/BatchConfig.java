package com.goldencity.batch.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.JpaTransactionManager;
import jakarta.persistence.EntityManagerFactory;

@Configuration
public class BatchConfig {

    // Spring Boot 3 + Batch 5에서는 @EnableBatchProcessing을 지우는 것이 관례입니다.
    // 지우면 알아서 DataSource와 TransactionManager를 찾아서 연결합니다.

    @Bean
    public JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}