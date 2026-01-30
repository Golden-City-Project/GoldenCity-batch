package com.goldencity.batch.config;

import org.springframework.context.annotation.Configuration;

// ========================================
// Vault 설정
// ========================================
// 피드백: ".env 대신 Vault 사용"
//
// Vault 장점:
// 1. 중앙화된 비밀 관리
// 2. 동적 시크릿 생성
// 3. 접근 감사 로그
// 4. 자동 암호화
//
// 사용 방법:
// 1. Vault 서버 실행
// 2. 환경변수 설정: VAULT_TOKEN, VAULT_HOST
// 3. Vault에 시크릿 저장:
//    vault kv put secret/goldencity-batch \
//      DB_USERNAME=root \
//      DB_PASSWORD=password \
//      GYEONGJU_API_KEY=your-key
// ========================================
@Configuration
public class VaultConfig {
    // application-vault.yml에서 자동 구성
}