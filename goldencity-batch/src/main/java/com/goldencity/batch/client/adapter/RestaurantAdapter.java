package com.goldencity.batch.client.adapter;

import com.goldencity.batch.client.dto.RestaurantApiDto;
import com.goldencity.batch.domain.restaurant.entity.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

// 식당 데이터 정규화 어댑터
@Component
public class RestaurantAdapter {

    // 메뉴별 음식점 변환
    public List<Restaurant> toMenuEntityList(List<RestaurantApiDto.Item> items) {
        if (items == null) return Collections.emptyList();

        return items.stream()
                .map(this::toMenuEntity)
                .filter(entity -> entity != null)
                .collect(Collectors.toList());
    }

    // 핫플레이스 변환
    public List<Restaurant> toHotplaceEntityList(List<RestaurantApiDto.Item> items) {
        if (items == null) return Collections.emptyList();

        return items.stream()
                .map(this::toHotplaceEntity)
                .filter(entity -> entity != null)
                .collect(Collectors.toList());
    }

    // 메뉴별 음식점 Entity 생성
    private Restaurant toMenuEntity(RestaurantApiDto.Item item) {
        // [널 처리 추가] 이름이 없는 데이터는 정규화에 실패한 것으로 간주합니다.
        if (item == null || item.getName() == null || item.getName().trim().isEmpty()) {
            return null;
        }

        MenuType menuType = MenuType.fromCodeName(item.getCodeName());

        return Restaurant.builder()
                .name(normalizeString(item.getName()))
                .address(normalizeString(item.getAddress()))
                .phoneNumber(normalizePhoneNumber(item.getPhoneNumber()))
                .restaurantType(RestaurantType.MENU)
                .menuType(menuType)
                .hotplaceType(null)
                .latitude(item.getLatitude())
                .longitude(item.getLongitude())
                .summary(normalizeString(item.getSummary()))
                .content(normalizeString(item.getContent()))
                .homepageUrl(normalizeString(item.getHomepageUrl()))
                .imageUrl(normalizeImageUrl(item.getImageUrl()))
                .keywords(normalizeString(item.getKeywords()))
                .build();
    }

    // 핫플레이스 Entity 생성
    private Restaurant toHotplaceEntity(RestaurantApiDto.Item item) {
        if (item == null || item.getName() == null || item.getName().trim().isEmpty()) {
            return null;
        }

        HotplaceType hotplaceType = HotplaceType.fromAreaName(item.getAreaName());

        return Restaurant.builder()
                .name(normalizeString(item.getName()))
                .address(normalizeString(item.getAddress()))
                .phoneNumber(normalizePhoneNumber(item.getPhoneNumber()))
                .restaurantType(RestaurantType.HOTPLACE)
                .menuType(null)
                .hotplaceType(hotplaceType)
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
        if (value == null || value.trim().isEmpty()) return null;
        return value.trim();
    }

    private String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) return null;

        String digits = phoneNumber.replaceAll("[^0-9]", "");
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