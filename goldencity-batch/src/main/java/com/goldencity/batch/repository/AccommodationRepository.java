package com.goldencity.batch.repository;

import com.goldencity.batch.domain.accommodation.entity.Accommodation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface AccommodationRepository extends JpaRepository<Accommodation, Long> {

    // 중복 체크용: 숙박은 Job에서 이름+주소로 키를 생성함
    Optional<Accommodation> findByNameAndAddress(String name, String address);

    // 전체 삭제
    @Modifying
    @Query("DELETE FROM Accommodation")
    void deleteAllInBatch();
}