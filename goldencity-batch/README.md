# GoldenCity Batch Server

경주 관광 데이터 수집 배치 서버

## 주요 기능

- **정기 배치**: 일요일 새벽 3시 자동 실행
- **재시도 로직**: 실패 시 1시간 간격 10번 재시도
- **알림 시스템**: Slack Webhook 통한 실패 알림
- **수동 실행**: 관리자 API 제공

## 기술 스택

- Spring Boot 3.2.1
- Spring Batch 5.x
- Java 21 (Virtual Thread)
- MySQL 8.0
- HashiCorp Vault

## 환경 설정

### 1. Vault 서버 설정
```bash
# Vault 서버 실행
vault server -dev

# 시크릿 저장
vault kv put secret/goldencity-batch \
  DB_USERNAME=root \
  DB_PASSWORD=your-password \
  GYEONGJU_API_KEY=your-api-key \
  SLACK_WEBHOOK_URL=your-webhook-url
```

### 2. 환경 변수 설정
```bash
export VAULT_TOKEN=your-vault-token
export VAULT_HOST=localhost
export VAULT_PORT=8200
```

### 3. MySQL 스키마 생성
```sql
CREATE DATABASE goldencity;
CREATE DATABASE goldencity_batch_meta;
```

## 실행 방법
```bash
# 빌드
./gradlew build

# 실행
./gradlew bootRun

# 또는 JAR 실행
java -jar build/libs/goldencity-batch-1.0.0.jar
```

## API 엔드포인트

### 수동 배치 실행
```
POST http://localhost:8081/admin/batch/manual
```

### 배치 상태 조회
```
GET http://localhost:8081/admin/batch/status
```

## 배치 스케줄

- **실행 시간**: 일요일 새벽 3시
- **Cron 표현식**: `0 0 3 ? * SUN`
- **재시도**: 실패 시 1시간 간격 10번

## 알림 설정

Slack Webhook을 통한 알림:
- 배치 최종 실패 시 자동 알림
- 재시도 후 성공 시 알림

## 로그 위치

- 콘솔: 실시간 로그
- 파일: `logs/batch.log` (최대 10MB, 30일 보관)

## 주의사항

- 배치 실행 중 서버 재시작 금지
- Vault 서버 연결 상태 확인
- 외부 API 키 유효성 주기적 확인