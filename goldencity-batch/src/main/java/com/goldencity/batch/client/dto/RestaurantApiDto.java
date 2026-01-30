package com.goldencity.batch.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

// 식당 API 응답 DTO (메뉴별 + 핫플레이스 공통)
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class RestaurantApiDto {

    private Response response;

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        private Header header;
        private Body body;
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Header {
        private String resultCode;
        private String resultMsg;
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Body {
        private Items items;
        private Object pageNo;
        private Object totalCount;

        // [널 처리 추가] API가 빈 결과일 때 items를 문자열("")로 주는 경우를 방어합니다.
        @JsonSetter("items")
        public void setItems(Object items) {
            if (items instanceof java.util.Map) {
                // Map으로 들어오면 다시 한번 Items 객체로 변환 시도
                try {
                    ObjectMapper mapper = new ObjectMapper();
                    this.items = mapper.convertValue(items, RestaurantApiDto.Items.class);
                } catch (Exception e) {
                    this.items = new RestaurantApiDto.Items(); // 실패하면 빈 객체
                }
            } else if (items instanceof String || items == null) {
                // 빈 문자열("")이나 null이 오면 무조건 빈 객체! 🌹
                this.items = new RestaurantApiDto.Items();
            } else {
                // 그 외엔 정상 캐스팅 시도
                this.items = (RestaurantApiDto.Items) items;
            }
        }
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Items {
        private List<Item> item;
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {
        @JsonProperty("CON_TITLE")
        private String name;

        @JsonProperty("CON_ADDRESS")
        private String address;

        @JsonProperty("CON_PHONE")
        private String phoneNumber;

        @JsonProperty("CODE_NAME")
        private String codeName;  // 메뉴별: 한식/중식/일식/양식

        @JsonProperty("AREA_NAME")
        private String areaName;  // 핫플레이스: 황리단길/숲머리음식단지 등

        @JsonProperty("CON_LATITUDE")
        private BigDecimal latitude;

        @JsonProperty("CON_LONGITUDE")
        private BigDecimal longitude;

        @JsonProperty("CON_SUMMARY")
        private String summary;

        @JsonProperty("CON_CONTENT")
        private String content;

        @JsonProperty("CON_HOMEPAGE")
        private String homepageUrl;

        @JsonProperty("CON_IMGFILENAME")
        private String imageUrl;


        @JsonProperty("CON_KEYWORDS")
        private String keywords;
    }
}