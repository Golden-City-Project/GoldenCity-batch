package com.goldencity.batch.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// 숙박 API 응답 DTO
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class AccommodationApiDto {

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

        // [널 처리 추가] 데이터가 없을 때 items가 빈 문자열("")로 오는 경우를 대비하여
        // 문자열일 경우 새로운 Items 객체를 생성하도록 방어합니다.
        // 이게 매일 문제를 일으키네 ㅡㅡ
        // 지금 코드가 API가 어떠한 값을 던져도 유연하게 다 받아내는 방어막코드
        @JsonSetter("items")
        public void setItems(Object items) {
            if (items instanceof java.util.Map) {
                // Map으로 들어오면 다시 한번 Items 객체로 변환 시도
                try {
                    ObjectMapper mapper = new ObjectMapper();
                    this.items = mapper.convertValue(items, AccommodationApiDto.Items.class);
                } catch (Exception e) {
                    this.items = new AccommodationApiDto.Items(); // 실패하면 빈 객체
                }
            } else if (items instanceof String || items == null) {
                // 빈 문자열("")이나 null이 오면 무조건 빈 객체!
                this.items = new AccommodationApiDto.Items();
            } else {
                // 그 외엔 정상 캐스팅 시도
                this.items = (AccommodationApiDto.Items) items;
            }
        }
    }

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Items {
        // [널 처리 추가] 리스트 자체를 초기화하여 NPE를 방지합니다.
        private List<Item> item = new ArrayList<>();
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
        private String codeName;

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