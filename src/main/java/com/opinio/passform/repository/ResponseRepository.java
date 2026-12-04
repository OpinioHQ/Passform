package com.opinio.passform.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.opinio.passform.domain.response.Response;

import jakarta.persistence.LockModeType;

public interface ResponseRepository extends JpaRepository<Response, UUID> {

	// 결과·분석·내보내기가 응답을 읽는 곳이다(AC20). 응답 상세 한 건은 아래 findSubmittedNotDeleted가 같은 조건으로 읽는다. submitted이면서 제작자가 삭제하지 않은 응답만 돌려준다.
	// 순서는 버전 → 제출 시각 → ID다. 분석 입력은 Response.toResponseRecord()로 바꾼다.
	@Query("""
			select r from Response r
			where r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			  and r.creatorDeletedAt is null
			order by r.formVersion, r.submittedAt, r.id
			""")
	List<Response> findSubmittedNotDeletedByFormId(@Param("formId") UUID formId);

	// 응답 상세(AC62)가 한 건만 읽는다. 대상 조건은 위 메서드와 같아야 한다(AC20). 다른 폼의 응답은 없는 응답이다.
	@Query("""
			select r from Response r
			where r.id = :responseId
			  and r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			  and r.creatorDeletedAt is null
			""")
	Optional<Response> findSubmittedNotDeleted(@Param("formId") UUID formId, @Param("responseId") UUID responseId);

	// 선착순 인원과 비교하는 현재 제출 응답 수다(SPEC 5절 187행). 위 메서드와 같은 범위를 센다.
	@Query("""
			select count(r) from Response r
			where r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			  and r.creatorDeletedAt is null
			""")
	long countSubmittedNotDeleted(@Param("formId") UUID formId);

	// 내가 만든 폼 목록의 response_count다(SPEC 5절 130행). 응답이 없는 폼은 결과에 없다.
	@Query("""
			select r.formId as formId, count(r) as responseCount from Response r
			where r.formId in :formIds
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			  and r.creatorDeletedAt is null
			group by r.formId
			""")
	List<FormResponseCount> countSubmittedNotDeletedByFormIds(@Param("formIds") Collection<UUID> formIds);

	// 로그인 사용자의 계정 초안. 폼당 하나다(V1 부분 유일 인덱스 uq_responses_login_draft, SPEC 5절 217행).
	@Query("""
			select r from Response r
			where r.userId = :userId
			  and r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.IN_PROGRESS
			""")
	Optional<Response> findDraft(@Param("userId") UUID userId, @Param("formId") UUID formId);

	// 초안을 바꾸거나 제출할 때 같은 행을 한 번에 하나씩 다룬다.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select r from Response r
			where r.userId = :userId
			  and r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.IN_PROGRESS
			""")
	Optional<Response> findDraftForUpdate(@Param("userId") UUID userId, @Param("formId") UUID formId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Response r where r.id = :responseId")
	Optional<Response> findByIdForUpdate(@Param("responseId") UUID responseId);

	// 내 폼함 has_draft의 근거다(SPEC 5절 211행). E5의 GET /me/forms가 쓴다.
	@Query("""
			select count(r) > 0 from Response r
			where r.userId = :userId
			  and r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.IN_PROGRESS
			""")
	boolean hasDraft(@Param("userId") UUID userId, @Param("formId") UUID formId);

	// 제출 이력(SPEC 5절 203행). 본인의 submitted 응답만, submitted_at 내림차순 → response_id 오름차순(AGENTS 5절).
	// 제작자가 지운 응답도 조회 전용 이력으로 남는다(SPEC 5절 235행).
	@Query("""
			select r from Response r
			where r.userId = :userId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			order by r.submittedAt desc, r.id
			""")
	List<Response> findSubmittedByUserId(@Param("userId") UUID userId);

	// 수정·취소할 본인 제출 응답의 폼. 폼 행을 먼저 잠그려고 응답 엔티티를 읽지 않고 ID만 구한다.
	@Query("""
			select r.formId from Response r
			where r.id = :responseId
			  and r.userId = :userId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			""")
	Optional<UUID> findFormIdOfSubmitted(@Param("responseId") UUID responseId, @Param("userId") UUID userId);

	// 취소 뒤 남은 본인 제출 기록이 있는지(AC17). 제작자가 지운 조회 전용 이력도 센다.
	@Query("""
			select count(r) > 0 from Response r
			where r.userId = :userId
			  and r.formId = :formId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			""")
	boolean existsSubmittedByUser(@Param("userId") UUID userId, @Param("formId") UUID formId);

	// 내 폼함 has_draft를 한 번에 구한다(SPEC 5절 211행).
	@Query("""
			select distinct r.formId from Response r
			where r.userId = :userId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.IN_PROGRESS
			""")
	List<UUID> findDraftFormIds(@Param("userId") UUID userId);

	// 내 폼함 submitted_at: 폼마다 본인 제출 기록 중 가장 최근 submitted_at(SPEC 5절 211행).
	@Query("""
			select r.formId as formId, max(r.submittedAt) as submittedAt from Response r
			where r.userId = :userId
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			group by r.formId
			""")
	List<LatestSubmission> findLatestSubmissions(@Param("userId") UUID userId);

	// 과거·마감 버전의 폼 첨부를 볼 수 있는지 판정한다(SPEC 5절 207~208행). 그 버전에 제출한 본인 응답이 있어야 한다.
	@Query("""
			select count(r) > 0 from Response r
			where r.userId = :userId
			  and r.formId = :formId
			  and r.formVersion in :versions
			  and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			""")
	boolean existsSubmittedInVersions(@Param("userId") UUID userId, @Param("formId") UUID formId,
			@Param("versions") Collection<Integer> versions);

	// 폼 삭제 때 함께 지우는 제출되지 않은 응답이다(SPEC 5절 219행).
	@Query("""
			select r from Response r
			where r.formId = :formId
			  and r.status <> com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			""")
	List<Response> findNotSubmittedByFormId(@Param("formId") UUID formId);

	// 체험 폼의 제출 응답 상한(SPEC 4절, AC96). 제작자가 지운 응답도 센다.
	@Query("""
			select count(r) from Response r
			where r.formId = :formId and r.status = com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED
			""")
	long countAllSubmitted(@Param("formId") UUID formId);

	// 체험 사용자 삭제(SPEC 4절, AC96). 체험 사용자가 만든 폼의 응답(누가 냈든)과 그 사용자의 작성 중 응답을 지운다.
	// 그 사용자가 다른 사람의 폼에 낸 제출 응답은 지우지 않는다. 다른 사람의 결과가 바뀌지 않게 아래에서 연결만 끊는다.
	@Modifying
	@Query("""
			delete from Response r
			where r.formId in (select f.id from Form f where f.ownerId = :userId)
			   or (r.userId = :userId and r.status <> com.opinio.passform.domain.analysis.ResponseStatus.SUBMITTED)
			""")
	int deleteByFormOwnerOrUserDraft(@Param("userId") UUID userId);

	// 체험 사용자가 다른 사람의 폼에 낸 제출 응답을 비로그인 응답으로 바꾼다. 체험 규칙상 생기지 않지만 사용자 행을 지우려면 필요하다.
	@Modifying
	@Query("update Response r set r.userId = null where r.userId = :userId")
	int detachUser(@Param("userId") UUID userId);

	interface LatestSubmission {

		UUID getFormId();

		Instant getSubmittedAt();

	}

	interface FormResponseCount {

		UUID getFormId();

		long getResponseCount();

	}

}
