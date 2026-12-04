package com.opinio.passform.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.opinio.passform.domain.user.User;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByOauthProviderAndOauthSubject(String oauthProvider, String oauthSubject);

	// 같은 사용자의 초안 첫 저장이 동시에 와도 한 번에 하나씩 처리해 폼당 한 건만 만든다(SPEC 5절 217행).
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :userId")
	Optional<User> findByIdForUpdate(@Param("userId") UUID userId);

	// 체험 사용자인지(SPEC 4절, AC96). 없는 사용자는 false다.
	boolean existsByIdAndOauthProvider(UUID id, String oauthProvider);

	// 체험 사용자의 마지막 요청 시각을 늦출 때만 바꾼다. 몇 분에 한 번만 부른다.
	@Modifying
	@Query("""
			update User u set u.lastActiveAt = :at
			where u.id = :userId and u.oauthProvider = :provider and (u.lastActiveAt is null or u.lastActiveAt < :at)
			""")
	int touchLastActive(@Param("userId") UUID userId, @Param("provider") String provider, @Param("at") Instant at);

	// 마지막 요청이 cutoff 이전인 체험 사용자. 삭제 스케줄러가 한 명씩 다시 잠가 확인한 뒤 지운다.
	// 예시 제작자(User.trialHost, subject가 host:로 시작)는 고르지 않는다. 짝인 체험 사용자를 지울 때 함께 지운다.
	@Query("""
			select u.id from User u
			where u.oauthProvider = :provider and u.oauthSubject not like 'host:%'
			  and (u.lastActiveAt is null or u.lastActiveAt <= :cutoff)
			order by u.id
			""")
	List<UUID> findIdsByProviderInactiveSince(@Param("provider") String provider, @Param("cutoff") Instant cutoff);

}
