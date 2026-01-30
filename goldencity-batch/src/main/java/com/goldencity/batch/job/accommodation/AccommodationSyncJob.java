package com.goldencity.batch.job.accommodation;

import com.goldencity.batch.client.AccommodationApiClient;
import com.goldencity.batch.client.adapter.AccommodationAdapter;
import com.goldencity.batch.client.dto.AccommodationApiDto;
import com.goldencity.batch.domain.accommodation.entity.Accommodation;
import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.repository.AccommodationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate; // 추가
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

// ========================================
// 숙박 데이터 동기화 배치 Job
// ========================================
// 역할: 경주시 공공 API에서 숙박업소 데이터 수집 및 저장
//
// 데이터 타입:
// - 호텔
// - 게스트하우스
// - 콘도
// - 한옥호텔
// - 오토캠핑/야영장
//
// 실행 흐름:
// 1. 외부 API 호출 → 전체 숙박업소 데이터 수집
// 2. 데이터 정규화 → CODE_NAME을 AccommodationType Enum으로 변환
// 3. 중복 제거 → 이름+주소 기준
// 4. 기존 데이터 삭제 → 전체 교체 방식
// 5. 새 데이터 저장
// ========================================
@Component
public class AccommodationSyncJob {

    private static final Logger log = LoggerFactory.getLogger(AccommodationSyncJob.class);
    private static final String JOB_NAME = "ACCOMMODATION_SYNC";

    private final AccommodationApiClient apiClient;
    private final AccommodationAdapter adapter;
    private final AccommodationRepository accommodationRepository;
    private final BatchExecutionLogRepository batchLogRepository;

    // Redis 캐시 삭제용 추가
    private final StringRedisTemplate redisTemplate;

    public AccommodationSyncJob(
            AccommodationApiClient apiClient,
            AccommodationAdapter adapter,
            AccommodationRepository accommodationRepository,
            BatchExecutionLogRepository batchLogRepository,
            StringRedisTemplate redisTemplate // 추가
    ) {
        this.apiClient = apiClient;
        this.adapter = adapter;
        this.accommodationRepository = accommodationRepository;
        this.batchLogRepository = batchLogRepository;
        this.redisTemplate = redisTemplate; // 추가
    }

    // ========================================
    // 배치 실행 메인 메서드
    // ========================================
    // @Transactional: 전체 작업이 하나의 트랜잭션
    //                 실패 시 전부 롤백하여 데이터 일관성 보장
    // ========================================
    @Transactional
    public void execute() {
        // 배치 시작 로그 생성
        BatchExecutionLog batchLog = BatchExecutionLog.start(JOB_NAME);
        batchLog = batchLogRepository.save(batchLog);

        try {
            log.info("========================================");
            log.info("[배치 시작] 숙박 데이터 동기화");
            log.info("========================================");

            // ========================================
            // 1단계: 외부 API에서 데이터 수집
            // ========================================
            // 페이징 방식으로 전체 숙박업소 데이터 수집
            log.info("[1단계] 외부 API 데이터 수집 시작");
            List<AccommodationApiDto.Item> apiItems = apiClient.fetchAllAccommodations();
            log.info("[1단계 완료] 수집된 원본 데이터: {}건", apiItems.size());

            // ========================================
            // 2단계: 데이터 정규화 (어댑터 패턴)
            // ========================================
            // 외부 API 형식 → 내부 Entity로 변환
            // - CODE_NAME → AccommodationType Enum 변환
            //   예: "호텔" → AccommodationType.HOTEL
            // - 전화번호 형식 통일
            // - 이미지 URL 보정
            // - 필수값 검증 (이름 없으면 제외)
            log.info("[2단계] 데이터 정규화 (Adapter) 시작");
            List<Accommodation> entities = adapter.toEntityList(apiItems);
            log.info("[2단계 완료] 정규화된 데이터: {}건", entities.size());
            log.info("[정제 통계] 제외된 데이터: {}건 (필수값 누락)", apiItems.size() - entities.size());

            // ========================================
            // 3단계: 중복 제거
            // ========================================
            // 같은 숙박업소가 여러 번 수집될 수 있어서 중복 제거
            // 기준: 이름 + 주소 조합 (대소문자, 공백 무시)
            // 정책: First-Win (먼저 나온 데이터 유지)
            log.info("[3단계] 중복 제거 시작");
            List<Accommodation> uniqueEntities = removeDuplicates(entities);
            log.info("[3단계 완료] 중복 제거 후: {}건", uniqueEntities.size());
            log.info("[중복 통계] 제거된 중복: {}건", entities.size() - uniqueEntities.size());

            // ========================================
            // 4단계: 기존 데이터 전체 삭제
            // ========================================
            // 전체 교체 방식 (Truncate & Insert)
            // 이유: 외부 API에서 삭제된 숙박업소도 우리 DB에서 제거
            log.info("[4단계] 기존 데이터 삭제 시작");
            accommodationRepository.deleteAllInBatch();
            accommodationRepository.flush();
            log.info("[4단계 완료] 기존 데이터 삭제 완료");

            // ========================================
            // 5단계: 새 데이터 저장
            // ========================================
            // saveAll(): 배치 insert로 한번에 저장 (성능 최적화)
            // flush(): 즉시 DB에 반영
            log.info("[5단계] 새 데이터 저장 시작");
            accommodationRepository.saveAll(uniqueEntities);
            accommodationRepository.flush();
            log.info("[5단계 완료] 새 데이터 저장: {}건", uniqueEntities.size());

            // ========================================
            // [추가] Redis 캐시 삭제 로직
            // ========================================
            clearCache();

            // 배치 성공 로그 기록
            batchLog.markSuccess(uniqueEntities.size());
            batchLogRepository.save(batchLog);

            log.info("========================================");
            log.info("[배치 성공] 최종 저장: {}건", uniqueEntities.size());
            log.info("========================================");

        } catch (Exception e) {
            // 배치 실패 처리
            log.error("========================================");
            log.error("[배치 실패] 에러: {}", e.getMessage(), e);
            log.error("========================================");

            batchLog.markFailed(e.getMessage());
            batchLogRepository.save(batchLog);

            throw e;  // 트랜잭션 롤백 유발
        }
    }

    // ========================================
    // Redis 캐시 삭제 로직
    // ========================================
    private void clearCache() {
        try {
            Set<String> keys = redisTemplate.keys("accommodations*");
            keys.addAll(redisTemplate.keys("accommodation-detail*"));

            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.info("[Redis Sentinel] 숙박 관련 캐시 {}건 삭제 완료 (데이터 동기화)", keys.size());
            }
        } catch (Exception e) {
            log.warn("[Redis Sentinel] 캐시 삭제 실패 (무시하고 진행): {}", e.getMessage());
        }
    }

    // ========================================
    // 중복 제거 로직
    // ========================================
    // 중복 판단: 이름 + 주소 조합
    // 처리: 먼저 나온 데이터 유지 (First-Win)
    // ========================================
    private List<Accommodation> removeDuplicates(List<Accommodation> entities) {
        Map<String, Accommodation> uniqueMap = new LinkedHashMap<>();

        for (Accommodation entity : entities) {
            String key = generateDuplicateKey(entity);

            if (!uniqueMap.containsKey(key)) {
                uniqueMap.put(key, entity);
            } else {
                log.debug("[중복 제거] 이름: {}, 주소: {}",
                        entity.getName(), entity.getAddress());
            }
        }

        return new ArrayList<>(uniqueMap.values());
    }

    // ========================================
    // 중복 판단 키 생성
    // ========================================
    // 형식: "이름|주소"
    // 정규화: 소문자 변환 + 공백 제거
    // ========================================
    private String generateDuplicateKey(Accommodation entity) {
        String name = entity.getName() != null ?
                entity.getName().toLowerCase().replaceAll("\\s+", "") : "";
        String address = entity.getAddress() != null ?
                entity.getAddress().toLowerCase().replaceAll("\\s+", "") : "";
        return name + "|" + address;
    }
}