package com.goldencity.batch.domain.tourspot.entity;

public enum AreaCode {
    CITY_CENTER("경주시내권"),
    BOMUN("보문관광단지권"),
    BULGUKSA("불국사권"),
    NAMSAN("남산권"),
    EAST_SEA("동해권"),
    WEST_NORTH("서악북부권");

    private final String description;

    AreaCode(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    // API 응답의 AREA_NAME을 Enum으로 변환
    public static AreaCode fromAreaName(String areaName) {
        if (areaName == null || areaName.trim().isEmpty()) {
            return CITY_CENTER;
        }

        if (areaName.contains("시내")) {
            return CITY_CENTER;
        } else if (areaName.contains("보문")) {
            return BOMUN;
        } else if (areaName.contains("불국사")) {
            return BULGUKSA;
        } else if (areaName.contains("남산")) {
            return NAMSAN;
        } else if (areaName.contains("동해")) {
            return EAST_SEA;
        } else if (areaName.contains("서부") || areaName.contains("북부") || areaName.contains("서악")) {
            return WEST_NORTH;
        }

        return CITY_CENTER;
    }
}