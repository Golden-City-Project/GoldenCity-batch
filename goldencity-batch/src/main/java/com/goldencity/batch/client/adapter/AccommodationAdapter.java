package com.goldencity.batch.client.adapter;

import com.goldencity.batch.client.dto.AccommodationApiDto;
import com.goldencity.batch.domain.accommodation.entity.Accommodation;
import com.goldencity.batch.domain.accommodation.entity.AccommodationType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

// 숙박 데이터 정규화 어댑터
@Component
public class AccommodationAdapter {

    public List<Accommodation> toEntityList(List<AccommodationApiDto.Item> items) {
        // [널 처리 추가] 리스트 자체가 null이면 빈 리스트를 반환합니다.
        if (items == null) {
            return Collections.emptyList();
        }

        return items.stream()
                .map(this::toEntity)
                .filter(entity -> entity != null)
                .collect(Collectors.toList());
    }

    private Accommodation toEntity(AccommodationApiDto.Item item) {
        // [널 처리 추가] item이 null이거나 이름이 없으면 저장 대상에서 제외합니다.
        if (item == null || item.getName() == null || item.getName().trim().isEmpty()) {
            return null;
        }

        AccommodationType accommodationType = AccommodationType.fromCodeName(item.getCodeName());

        return Accommodation.builder()
                .name(normalizeString(item.getName()))
                .address(normalizeString(item.getAddress()))
                .phoneNumber(normalizePhoneNumber(item.getPhoneNumber()))
                // [널 처리 추가] 타입이 없으면 기본값인 HOTEL로 설정합니다.
                .accommodationType(accommodationType != null ? accommodationType : AccommodationType.HOTEL)
                .latitude(item.getLatitude())
                .longitude(item.getLongitude())
                .summary(normalizeString(item.getSummary()))
                .content(normalizeString(item.getContent()))
                .homepageUrl(normalizeString(item.getHomepageUrl()))
                .imageUrl(normalizeImageUrl(item.getImageUrl()))
                .keywords(normalizeString(item.getKeywords()))
                .build();
    }

    private String normalizeString(String value) {
        // [널 처리 추가] 문자열이 null이면 null로 반환하고 공백을 제거합니다.
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            return null;
        }

        String digits = phoneNumber.replaceAll("[^0-9]", "");

        // [널 처리 추가] 숫자가 없으면 null을 반환합니다.
        if (digits.isEmpty()) return null;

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

    private String normalizeImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            return null;
        }

        String normalized = imageUrl.trim();

        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://www.gyeongju.go.kr/" + normalized;
        }

        return normalized;
    }
}