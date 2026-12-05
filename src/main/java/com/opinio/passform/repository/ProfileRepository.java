package com.opinio.passform.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.opinio.passform.domain.user.Profile;

public interface ProfileRepository extends JpaRepository<Profile, UUID> {

	// 생성 시각 내림차순 → id 오름차순(AGENTS 5절).
	List<Profile> findByUserIdOrderByCreatedAtDescIdAsc(UUID userId);

	// 남의 프로필은 없는 것과 같다(AC2).
	Optional<Profile> findByIdAndUserId(UUID id, UUID userId);

	long countByUserId(UUID userId);

	// 체험 사용자 삭제(SPEC 4절, AC96).
	@Modifying
	@Query("delete from Profile p where p.userId = :userId")
	int deleteByUserId(@Param("userId") UUID userId);

}
