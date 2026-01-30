package com.goldencity.batch;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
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
public class GoldencityBatchApplication implements CommandLineRunner {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	public static void main(String[] args) {
		SpringApplication.run(GoldencityBatchApplication.class, args);
	}

	// 앱이 켜질 때 실행
	@Override
	public void run(String... args) throws Exception {
		try {
			// 오라클 26ai야, ADMIN 유저한테 테이블 만들 공간 좀 넉넉히 줘라
			jdbcTemplate.execute("ALTER USER ADMIN QUOTA UNLIMITED ON DATA");
			System.out.println("권한 설정 완료");
		} catch (Exception e) {
			System.out.println("권한 설정 알림 : 이미 설정되어 있거나 다음단계로" + e.getMessage());
		}
	}
}

