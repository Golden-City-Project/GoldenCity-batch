package com.goldencity.batch.repository;

import com.goldencity.batch.domain.tourspot.entity.TourSpot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

// 배치 전용 TourSpot Repository
public interface TourSpotRepository extends JpaRepository<TourSpot, Long> {

    // 중복 체크용: 이름과 주소로 조회
    Optional<TourSpot> findByNameAndAddress(String name, String address);

    // 전체 삭제 (배치 시작 시)
    @Modifying
    @Query("DELETE FROM TourSpot")
    void deleteAllInBatch();
}