package com.goldencity.batch.repository;

import com.goldencity.batch.domain.restaurant.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    // 중복 체크용: 식당은 Job에서 이름+주소로 키를 생성함
    Optional<Restaurant> findByNameAndAddress(String name, String address);

    // 전체 삭제 (배치 성능 최적화)
    @Modifying
    @Query("DELETE FROM Restaurant")
    void deleteAllInBatch();
}