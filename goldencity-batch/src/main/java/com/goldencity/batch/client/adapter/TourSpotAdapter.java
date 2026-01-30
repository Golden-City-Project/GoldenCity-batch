package com.goldencity.batch.client.adapter;

import com.goldencity.batch.client.dto.TourSpotApiDto;
import com.goldencity.batch.domain.tourspot.entity.AreaCode;
import com.goldencity.batch.domain.tourspot.entity.TourSpot;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

// 관광지 데이터 정규화 어댑터
// 외부 API의 다양한 형식을 내부 표준 Entity로 변환
@Component
public class TourSpotAdapter {

    // 여러 Item을 Entity 리스트로 변환
    public List<TourSpot> toEntityList(List<TourSpotApiDto.Item> items) {
        // [널 처리 추가] 입력 리스트 자체가 null인 경우 빈 리스트 반환하여 NPE 방지
        if (items == null) {
            return Collections.emptyList();
        }

        return items.stream()
                .map(this::toEntity)
                .filter(entity -> entity != null)  // 정제 실패한 데이터 제외
                .collect(Collectors.toList());
    }

    // 단일 Item을 Entity로 변환 (정규화)
    private TourSpot toEntity(TourSpotApiDto.Item item) {
        // [널 처리 추가] item 객체 자체가 null인 경우 방어
        if (item == null) {
            return null;
        }

        // 필수 데이터 검증
        if (item.getName() == null || item.getName().trim().isEmpty()) {
            return null;
        }

        // 권역명 → Enum 변환
        AreaCode areaCode = AreaCode.fromAreaName(item.getArea());

        // Entity 생성
        return TourSpot.builder()
                .name(normalizeString(item.getName()))
                .address(normalizeString(item.getAddress()))
                .phoneNumber(normalizePhoneNumber(item.getPhoneNumber()))
                .areaCode(areaCode)
                .latitude(item.getLatitude())
                .longitude(item.getLongitude())
                .content(normalizeString(item.getContent()))
                .imageUrl(normalizeImageUrl(item.getImageUrl()))
                .build();
    }

    // 문자열 공백 제거 및 널 방어
    private String normalizeString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null; // DB에 null로 저장하거나 필요시 ""로 변경 가능
        }
        return value.trim();
    }

    // 전화번호 형식 통일
    private String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            return null;
        }

        String digits = phoneNumber.replaceAll("[^0-9]", "");

        // [널 처리 보완] 숫자 추출 결과가 비어있는 경우 방어
        if (digits.isEmpty()) {
            return null;
        }

        if (digits.length() == 10 && digits.startsWith("0")) {
            return digits.substring(0, 3) + "-" +
                    digits.substring(3, 6) + "-" +
                    digits.substring(6);
        } else if (digits.length() == 9 && digits.startsWith("02")) {
            return digits.substring(0, 2) + "-" +
                    digits.substring(2, 5) + "-" +
                    digits.substring(5);
        }

        return phoneNumber.trim();
    }

    // 이미지 URL 정규화
    private String normalizeImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            return null;
        }

        String normalized = imageUrl.trim();

        // http:// 또는 https://로 시작하지 않으면 추가
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://www.gyeongju.go.kr/" + normalized;
        }

        return normalized;
    }
}