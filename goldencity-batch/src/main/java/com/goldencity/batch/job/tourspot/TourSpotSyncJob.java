package com.goldencity.batch.job.tourspot;

import com.goldencity.batch.client.TourSpotApiClient;
import com.goldencity.batch.client.adapter.TourSpotAdapter;
import com.goldencity.batch.client.dto.TourSpotApiDto;
import com.goldencity.batch.domain.tourspot.entity.TourSpot;
import com.goldencity.batch.job.meta.BatchExecutionLog;
import com.goldencity.batch.job.meta.BatchExecutionLogRepository;
import com.goldencity.batch.repository.TourSpotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate; // 추가
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

// ========================================
// 관광지 데이터 동기화 배치 Job
// ========================================
// 역할: 경주시 공공 API에서 관광지 데이터를 가져와서 DB에 저장
//
// 실행 순서:
// 1. 외부 API 호출 (TourSpotApiClient)
// 2. 데이터 정규화 (TourSpotAdapter) - 외부 API 형식을 내부 Entity로 변환
// 3. 중복 제거 (이름+주소 기준)
// 4. 기존 데이터 삭제 (전체 교체 방식)
// 5. 새 데이터 저장
// 6. 로그 기록 (성공/실패 여부)
//
// 트랜잭션: 전체 작업이 하나의 트랜잭션으로 묶임
//           → 중간에 실패하면 전부 롤백되어 데이터 일관성 보장
// ========================================
@Component
public class TourSpotSyncJob {

    private static final Logger log = LoggerFactory.getLogger(TourSpotSyncJob.class);
    private static final String JOB_NAME = "TOUR_SPOT_SYNC";

    // 외부 API 호출 담당
    private final TourSpotApiClient apiClient;

    // 외부 데이터를 내부 Entity로 변환 (어댑터 패턴)
    private final TourSpotAdapter adapter;

    // DB 저장 담당
    private final TourSpotRepository tourSpotRepository;

    // 배치 실행 로그 저장 (성공/실패 추적)
    private final BatchExecutionLogRepository batchLogRepository;

    // Redis 캐시 삭제용 추가
    private final StringRedisTemplate redisTemplate;

    public TourSpotSyncJob(
            TourSpotApiClient apiClient,
            TourSpotAdapter adapter,
            TourSpotRepository tourSpotRepository,
            BatchExecutionLogRepository batchLogRepository,
            StringRedisTemplate redisTemplate // 추가
    ) {
        this.apiClient = apiClient;
        this.adapter = adapter;
        this.tourSpotRepository = tourSpotRepository;
        this.batchLogRepository = batchLogRepository;
        this.redisTemplate = redisTemplate; // 추가
    }

    // ========================================
    // 배치 실행 메인 메서드
    // ========================================
    // @Transactional: 이 메서드 안의 모든 DB 작업이 하나의 트랜잭션
    //                 중간에 Exception 발생 시 자동 롤백
    // ========================================
    @Transactional
    public void execute() {
        // 배치 시작 로그 생성 (상태: RUNNING)
        BatchExecutionLog batchLog = BatchExecutionLog.start(JOB_NAME);
        batchLog = batchLogRepository.save(batchLog);

        try {
            log.info("========================================");
            log.info("[배치 시작] 관광지 데이터 동기화");
            log.info("========================================");

            // ========================================
            // 1단계: 외부 API에서 데이터 수집
            // ========================================
            // API를 페이징 방식으로 호출하여 전체 데이터 수집
            // 예: 페이지 1 (100개) → 페이지 2 (100개) → ... 반복
            // ========================================
            log.info("[1단계] 외부 API 데이터 수집 시작");
            List<TourSpotApiDto.Item> apiItems = apiClient.fetchAllTourSpots();
            log.info("[1단계 완료] 수집된 원본 데이터: {}건", apiItems.size());

            // 데이터 업뎃 안됐을때 기존의 것 삭제못시키게 방어막
            if (apiItems.isEmpty()) {
                log.warn("[중단] 외부 API에서 가져온 데이터가 0건입니다. 기존 데이터를 유지하고 종료합니다.");
                return; // 여기서 끝내야 4단계(삭제)로 안 넘어가!
            }

            // ========================================
            // 2단계: 데이터 정규화 (어댑터 패턴)
            // ========================================
            // 외부 API의 JSON 형식 → 내부 Entity 객체로 변환
            // - 권역명 문자열 → AreaCode Enum 변환
            // - 전화번호 형식 통일 (054-123-4567)
            // - 이미지 URL 보정
            // - 필수값 없는 데이터 필터링
            // ========================================
            log.info("[2단계] 데이터 정규화 (Adapter) 시작");
            List<TourSpot> entities = adapter.toEntityList(apiItems);
            log.info("[2단계 완료] 정규화된 데이터: {}건", entities.size());
            log.info("[정제 통계] 제외된 데이터: {}건 (필수값 누락)", apiItems.size() - entities.size());

            // ========================================
            // 3단계: 중복 제거
            // ========================================
            // 같은 관광지가 여러 번 나올 수 있어서 중복 제거
            // 기준: 이름 + 주소 조합
            // 정책: 먼저 나온 데이터 유지 (First-Win)
            // ========================================
            log.info("[3단계] 중복 제거 시작");
            List<TourSpot> uniqueEntities = removeDuplicates(entities);
            log.info("[3단계 완료] 중복 제거 후: {}건", uniqueEntities.size());
            log.info("[중복 통계] 제거된 중복: {}건", entities.size() - uniqueEntities.size());

            // ========================================
            // 4단계: 기존 데이터 전체 삭제
            // ========================================
            // 전체 교체 방식 (Truncate & Insert)
            // 이유: 외부 API에서 삭제된 관광지도 우리 DB에서 제거하기 위함
            // deleteAllInBatch(): DELETE FROM tour_spots (빠른 삭제)
            // flush(): 즉시 DB에 반영
            // ========================================
            log.info("[4단계] 기존 데이터 삭제 시작");
            tourSpotRepository.deleteAllInBatch();
            tourSpotRepository.flush();
            log.info("[4단계 완료] 기존 데이터 삭제 완료");

            // ========================================
            // 5단계: 새 데이터 저장
            // ========================================
            // saveAll(): 배치 insert로 한번에 저장 (성능 최적화)
            // flush(): 즉시 DB에 반영
            // ========================================
            log.info("[5단계] 새 데이터 저장 시작");
            tourSpotRepository.saveAll(uniqueEntities);
            tourSpotRepository.flush();
            log.info("[5단계 완료] 새 데이터 저장: {}건", uniqueEntities.size());

            // ========================================
            // [추가] Redis 캐시 삭제 로직
            // DB 데이터가 변경되었으므로 기존 캐시를 비워줌
            // ========================================
            clearCache();

            // ========================================
            // 배치 성공 로그 기록
            // ========================================
            // 상태를 RUNNING → SUCCESS로 변경
            // 저장된 레코드 수 기록
            // ========================================
            batchLog.markSuccess(uniqueEntities.size());
            batchLogRepository.save(batchLog);

            log.info("========================================");
            log.info("[배치 성공] 최종 저장: {}건", uniqueEntities.size());
            log.info("========================================");

        } catch (Exception e) {
            // ========================================
            // 배치 실패 처리
            // ========================================
            // 상태를 RUNNING → FAILED로 변경
            // 에러 메시지 기록
            // Exception을 다시 throw하여 트랜잭션 롤백 유발
            // ========================================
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
            Set<String> keys = redisTemplate.keys("tourspots*");
            keys.addAll(redisTemplate.keys("tourspot-detail*"));
            keys.addAll(redisTemplate.keys("tourspots-by-area*"));
            keys.addAll(redisTemplate.keys("tourspots-search*"));

            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.info("[Redis Sentinel] 관광지 캐시 {}건 삭제 완료 (데이터 동기화)", keys.size());
            }
        } catch (Exception e) {
            log.warn("[Redis Sentinel] 캐시 삭제 실패 (무시하고 진행): {}", e.getMessage());
        }
    }

    // ========================================
    // 중복 제거 로직
    // ========================================
    // 목적: 같은 관광지가 여러 번 수집되는 것 방지
    //
    // 중복 판단 기준:
    // - 이름 + 주소 조합이 같으면 중복으로 간주
    // - 대소문자 무시, 공백 제거 후 비교
    //
    // 중복 처리 정책:
    // - First-Win: 먼저 나온 데이터를 유지
    // - LinkedHashMap 사용으로 입력 순서 보장
    // ========================================
    private List<TourSpot> removeDuplicates(List<TourSpot> entities) {
        // LinkedHashMap: 입력 순서 유지하는 Map
        // Key: 중복 판단 키 (이름+주소)
        // Value: TourSpot Entity
        Map<String, TourSpot> uniqueMap = new LinkedHashMap<>();

        for (TourSpot entity : entities) {
            // 중복 판단 키 생성 (예: "불국사|경주시불국로...")
            String key = generateDuplicateKey(entity);

            // 아직 이 키가 없으면 추가 (First-Win)
            if (!uniqueMap.containsKey(key)) {
                uniqueMap.put(key, entity);
            } else {
                // 이미 있으면 무시 (중복 제거)
                log.debug("[중복 제거] 이름: {}, 주소: {}",
                        entity.getName(), entity.getAddress());
            }
        }

        // Map의 값들만 추출하여 List로 반환
        return new ArrayList<>(uniqueMap.values());
    }

    // ========================================
    // 중복 판단 키 생성
    // ========================================
    // 예시:
    // 입력: name="불국사", address="경주시 불국로 385"
    // 출력: "불국사|경주시불국로385"
    //
    // 처리:
    // - 소문자 변환 (대소문자 무시)
    // - 공백 제거
    // - | 로 이름과 주소 구분
    // ========================================
    private String generateDuplicateKey(TourSpot entity) {
        // 이름 정규화 (소문자 + 공백제거)
        String name = entity.getName() != null ?
                entity.getName().toLowerCase().replaceAll("\\s+", "") : "";

        // 주소 정규화 (소문자 + 공백제거)
        String address = entity.getAddress() != null ?
                entity.getAddress().toLowerCase().replaceAll("\\s+", "") : "";

        // "이름|주소" 형태로 결합
        return name + "|" + address;
    }
}