package com.opinio.passform.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.opinio.passform.domain.form.Form;

import jakarta.persistence.LockModeType;

public interface FormRepository extends JpaRepository<Form, UUID> {

	// 제출이 폼 행을 잠가 선착순 인원 확인과 마감을 한 번에 하나씩 처리한다(AC85).
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select f from Form f where f.id = :formId")
	Optional<Form> findByIdForUpdate(@Param("formId") UUID formId);

	// 제출을 제작자별로 줄 세울 때 잠금 전에 읽는다. 소유자는 바뀌지 않으므로 잠그지 않고 읽어도 된다.
	@Query("select f.ownerId from Form f where f.id = :formId")
	Optional<UUID> findOwnerIdById(@Param("formId") UUID formId);

	Optional<Form> findBySlug(String slug);

	// 내가 만든 폼 목록의 순서다(AGENTS 5절). 삭제된 폼은 빠진다.
	List<Form> findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDescIdAsc(UUID ownerId);

	// 체험 사용자의 폼 수 상한(SPEC 4절, AC96). 지운 폼도 센다. 만들고 지우기를 되풀이해 상한을 넘지 못하게 한다.
	long countByOwnerId(UUID ownerId);

	// 체험 사용자 삭제(SPEC 4절, AC96). 체험 사용자가 만든 폼(삭제한 폼 포함)에 딸린 행을 한 번에 지운다.
	@Modifying
	@Query("delete from Form f where f.ownerId = :ownerId")
	int deleteByOwnerId(@Param("ownerId") UUID ownerId);

}
