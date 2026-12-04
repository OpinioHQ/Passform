package com.opinio.passform.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.opinio.passform.domain.form.FormVersion;
import com.opinio.passform.domain.form.FormVersionId;

public interface FormVersionRepository extends JpaRepository<FormVersion, FormVersionId> {

	// 첨부가 어느 버전에서 참조되는지 볼 때 쓴다.
	List<FormVersion> findByFormId(UUID formId);

	// 체험 사용자 삭제(SPEC 4절, AC96). 체험 사용자가 만든 폼(삭제한 폼 포함)에 딸린 행을 한 번에 지운다.
	@Modifying
	@Query("delete from FormVersion v where v.formId in (select f.id from Form f where f.ownerId = :ownerId)")
	int deleteByFormOwnerId(@Param("ownerId") UUID ownerId);

}
