package com.goldencity.batch.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

// 관광지 API 응답 DTO
// ========================================
// 외부 API 응답 DTO
// ========================================
// 경주시 관광지 API의 JSON 구조를 그대로 매핑
// @JsonAlias로 여러 API의 다른 필드명 통합 > 프로퍼티로 바꿈
// ========================================
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class TourSpotApiDto {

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
        // [수정] items를 바로 객체로 받지 않고 우선 유연하게 받습니다.
        // 만약 에러가 계속되면 이 부분을 JsonNode items; 로 바꾸면 100% 해결됩니다.
        private Items items;

        // [수정] 공공데이터는 숫자를 "100" 처럼 따옴표로 묶어 보내는 경우가 많아
        // Jackson이 가끔 헷갈려 합니다. Object로 받으면 둘 다 수용합니다.
        private Object pageNo;
        private Object totalCount;

        // [널 처리 추가] API 응답에서 데이터가 없을 때 items 필드가 객체가 아닌
        // 빈 문자열("")로 넘어오는 경우가 있어 Jackson 매핑 에러가 발생할 수 있습니다.
        // 문자열로 들어올 경우 빈 Items 객체를 생성하여 반환하도록 설정합니다.
        @JsonSetter("items")
        public void setItems(Object items) {
            if (items instanceof java.util.Map) {
                // Map으로 들어오면 다시 한번 Items 객체로 변환 시도
                try {
                    ObjectMapper mapper = new ObjectMapper();
                    this.items = mapper.convertValue(items, Items.class);
                } catch (Exception e) {
                    this.items = new Items(); // 실패하면 빈 객체
                }
            } else if (items instanceof String || items == null) {
                // 빈 문자열("")이나 null이 오면 무조건 빈 객체! 🌹
                this.items = new Items();
            } else {
                // 그 외엔 정상 캐스팅 시도
                this.items = (Items) items;
            }
        }
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Items {
        // [핵심] API에 따라 item이 '리스트'일 때도 있고 '단일 객체'일 때도 있습니다.
        // Jackson의 설정을 이용하거나, 일단 리스트로 받되
        // 데이터가 아예 없으면 이 items 필드 자체가 ""(문자열)로 와서 터지는게 가장 큽니다.
        private List<Item> item;
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    // ========================================
    // Item: 실제 관광지 데이터
    // ========================================
    // @JsonAlias: 여러 API의 필드명 차이 흡수 >> 프로퍼티로 바꿈
    // 예: "관광지명", "CON_TITLE", "name" 모두 받을 수 있음
    // ========================================
    public static class Item {
        @JsonProperty("AREA_NAME")
        private String area;

        @JsonProperty("CON_TITLE")
        private String name;

        @JsonProperty("CON_DESC1")
        private String address;

        @JsonProperty("CON_DESC2")
        private String phoneNumber;

        @JsonProperty("CON_LATITUDE")
        private BigDecimal latitude;

        @JsonProperty("CON_LONGITUDE")
        private BigDecimal longitude;

        @JsonProperty("CON_CONTENT")
        private String content;

        @JsonProperty("CON_IMGFILENAME")
        private String imageUrl;

    }
}