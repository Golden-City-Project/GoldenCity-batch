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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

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

	public static void main(String[] args){
		// JVM 시작하자마자 오라클월렛 경로설정
		// 부트 시작전에 이미 설정완료,
		// DataSource 초기화 할때(DB접속시도할때) 월렛 경로를 알고있음.
		String tnsAdmin = System.getenv("TNS_ADMIN");
		if (tnsAdmin == null) {
			// 환경변수 없으면 기본 경로 사용
			tnsAdmin = "E:\\oracle\\wallet\\goldencity\\Wallet_GoldenCityDB";
		}

		// sqlnet.ora 동적생성 (오라클 JDBC가 sqlnet.ora 파일을 읽을때 환경변수를 해석못함)
		// 절대경로로 변경이 아닌 자바에서 동적으로 파일생성(런타임에 자동 생성)
		try {
			createSqlnetOra(tnsAdmin);
		} catch (IOException e) {
			System.err.println("XXXsqlnet.ora 생성 실패XXX: " + e.getMessage());
			System.exit(1);
		}

		System.setProperty("oracle.net.tns_admin", tnsAdmin);
		System.out.println("[배치서버] Oracle Wallet 경로 설정: " + tnsAdmin);

		// Spring Boot 시작
		SpringApplication.run(GoldencityBatchApplication.class, args);
	}

	// sqlnet.ora 파일 동적 생성
	private static void createSqlnetOra(String walletPath) throws IOException {
		Path sqlnetPath = Paths.get(walletPath, "sqlnet.ora");

		String content = String.format(
				"WALLET_LOCATION = (SOURCE = (METHOD = file) (METHOD_DATA = (DIRECTORY=\"%s\")))%n" +
						"SSL_SERVER_DN_MATCH=yes%n",
				walletPath.replace("\\", "\\\\") // Windows 경로 이스케이프
		);

		Files.writeString(sqlnetPath, content);
		System.out.println("✅ sqlnet.ora 생성 완료: " + sqlnetPath);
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

