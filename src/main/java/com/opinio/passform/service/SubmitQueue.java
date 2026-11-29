package com.opinio.passform.service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

// 같은 제작자의 제출을 이 서버 메모리에서 먼저 줄 세운다(#183).
// 제출 트랜잭션은 폼 행 → 소유자 행 → 초안 행을 잠그므로 같은 제작자의 제출은 어차피 하나씩 처리된다.
// DB 잠금에서 기다리면 기다리는 동안 DB 연결을 쥐어 조회까지 연결을 못 얻으므로, 연결 없이 여기서 기다린다.
// 정확성(선착순 인원, 500MB)은 그대로 DB 잠금이 맡는다. 이 줄은 연결을 아끼기만 하고 서버마다 따로다.
// 교착이 없는 이유: 여기서 기다리는 스레드는 트랜잭션이 없어 DB 잠금을 쥐지 않는다(트랜잭션 안이면 줄을 서지 않는다).
// 이 줄을 잡은 스레드만 DB 잠금을 기다리고, DB 잠금을 쥔 다른 경로(초안·수정·첨부·폼 저장)는 이 줄을 기다리지 않는다.
// 대기는 30초까지다. 줄이 생기기 전에는 DB 연결 대기(Hikari 기본 30초)를 넘기면 500 internal_error였으므로 같은 상한과
// 같은 응답을 유지한다(SPEC 변경 없음). 상한이 없으면 줄 선 제출이 요청 스레드를 모두 붙잡아 다른 폼의 조회까지 멈출 수 있다.
@Service
public class SubmitQueue {

	static final Duration MAX_WAIT = Duration.ofSeconds(30);

	private static final Logger log = LoggerFactory.getLogger(SubmitQueue.class);

	private final SubmissionService submissions;

	private final long maxWaitNanos;

	private final ConcurrentHashMap<UUID, Line> lines = new ConcurrentHashMap<>();

	@Autowired
	public SubmitQueue(SubmissionService submissions) {
		this(submissions, MAX_WAIT);
	}

	// 시험에서 대기 상한을 짧게 준다.
	SubmitQueue(SubmissionService submissions, Duration maxWait) {
		this.submissions = submissions;
		this.maxWaitNanos = maxWait.toNanos();
	}

	// 파일 없는 제출. 제작자 ID는 짧은 읽기 트랜잭션으로 얻고, 그 트랜잭션이 끝난 뒤 줄을 선다.
	// 없는 폼이면 줄 없이 제출로 넘겨 지금과 같은 순서로 판정한다.
	public SubmissionResult submit(SubmitCommand command) {
		return submissions.ownerOf(command.formId())
			.map(ownerId -> inLine(ownerId, command.formId(), () -> submissions.submit(command)))
			.orElseGet(() -> submissions.submit(command));
	}

	// 파일 있는 제출. 업로드는 이 줄 밖에서 끝내고, 잠금 안의 최종 판정과 저장만 줄 안에서 한다.
	// 줄에서 시간이 넘어 500이 되면 호출자(ResponseFileService)가 올린 원본을 지운다.
	public SubmissionResult submit(UUID ownerId, SubmitCommand command, List<StoredFile> files) {
		return inLine(ownerId, command.formId(), () -> submissions.submit(command, files));
	}

	<T> T inLine(UUID ownerId, UUID formId, Supplier<T> action) {
		// 이미 트랜잭션 안이면 DB 잠금을 쥔 채 줄을 기다릴 수 있으므로 줄을 서지 않고 바로 부른다(교착 방지).
		// 요청 경로(controller, ResponseFileService)에는 트랜잭션이 없어 여기로 오지 않는다. 정확성은 그대로 DB 잠금이 맡는다.
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			return action.get();
		}
		Line line = lines.compute(ownerId, (id, found) -> {
			Line joined = found == null ? new Line() : found;
			joined.users++;
			return joined;
		});
		try {
			acquire(line, formId);
			// 잠금을 얻은 경우에만 여기로 온다. 얻지 못했는데 풀면 IllegalMonitorStateException이다.
			try {
				return action.get();
			}
			finally {
				line.lock.unlock();
			}
		}
		finally {
			// 기다리거나 쓰는 요청이 없으면 줄을 지운다. 시간 초과·인터럽트로 빠지는 요청도 여기를 지난다.
			lines.computeIfPresent(ownerId, (id, found) -> --found.users == 0 ? null : found);
		}
	}

	// 차례가 오지 않거나 기다리다 인터럽트되면 저장하지 않고 500 internal_error로 끝낸다.
	// 기대한 과부하라 스택 없이 한 줄만 남긴다. 개인정보가 없는 form_id만 적는다.
	private void acquire(Line line, UUID formId) {
		boolean acquired;
		try {
			acquired = line.lock.tryLock(maxWaitNanos, TimeUnit.NANOSECONDS);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			log.warn("제출 줄을 기다리다 인터럽트됨 form_id={}", formId);
			throw new DomainException(ErrorCode.INTERNAL_ERROR);
		}
		if (!acquired) {
			log.warn("제출 줄 대기 시간 초과({}ms) form_id={}", TimeUnit.NANOSECONDS.toMillis(maxWaitNanos), formId);
			throw new DomainException(ErrorCode.INTERNAL_ERROR);
		}
	}

	// 시험용: 그 제작자의 줄에서 기다리는 요청 수.
	int waiting(UUID ownerId) {
		Line line = lines.get(ownerId);
		return line == null ? 0 : line.lock.getQueueLength();
	}

	// 시험용: 그 제작자의 줄을 쓰거나 기다리는 요청 수(줄이 없으면 0).
	int users(UUID ownerId) {
		int[] users = { 0 };
		// users는 compute 안에서만 읽고 쓴다.
		lines.computeIfPresent(ownerId, (id, found) -> {
			users[0] = found.users;
			return found;
		});
		return users[0];
	}

	// 시험용: 남아 있는 줄 수.
	int lineCount() {
		return lines.size();
	}

	// users는 lines.compute 안에서만 바꾼다(같은 키의 compute는 한 번에 하나씩 돈다).
	private static final class Line {

		private final ReentrantLock lock = new ReentrantLock(true);

		private int users;

	}

}
