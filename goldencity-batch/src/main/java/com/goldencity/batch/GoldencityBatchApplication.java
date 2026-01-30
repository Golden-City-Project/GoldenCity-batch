package com.goldencity.batch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableJpaAuditing
// basePackages를 확실히 지정하고, Redis 리포지토리가 섞이지 않게 차단합니다.
@EnableJpaRepositories(
		basePackages = {
				"com.goldencity.batch.job.meta",
				"com.goldencity.batch.repository"
		},
		excludeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = org.springframework.data.redis.repository.configuration.EnableRedisRepositories.class)
)
public class GoldencityBatchApplication {
	public static void main(String[] args) {
		SpringApplication.run(GoldencityBatchApplication.class, args);
	}
}