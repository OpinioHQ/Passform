package com.opinio.passform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.opinio.passform.domain.error.DomainException;
import com.opinio.passform.domain.error.ErrorCode;

// #183: 제작자별 제출 줄. 저장소 없이 줄의 성질만 본다(연결 점유와 인원은 SubmitQueueDatabaseTest).
class SubmitQueueTest {

	private static final UUID FORM_ID = UUID.randomUUID();

	private final SubmissionService submissions = mock(SubmissionService.class);

	private final SubmitQueue queue = new SubmitQueue(submissions);

	@Test
	void 먼저_기다린_요청부터_차례로_처리하고_끝나면_줄을_지운다() throws Exception {
		UUID ownerId = UUID.randomUUID();
		List<Integer> order = new CopyOnWriteArrayList<>();
		List<Thread> waiters = new ArrayList<>();
		queue.inLine(ownerId, FORM_ID, () -> {
			for (int i = 0; i < 5; i++) {
				int number = i;
				Thread waiter = new Thread(() -> queue.inLine(ownerId, FORM_ID, () -> order.add(number)));
				waiter.start();
				waiters.add(waiter);
				await(() -> queue.waiting(ownerId) == number + 1);
			}
			return null;
		});
		for (Thread waiter : waiters) {
			waiter.join(10_000);
		}

		assertThat(order).containsExactly(0, 1, 2, 3, 4);
		assertThat(queue.lineCount()).isZero();
	}

	@Test
	void 다른_제작자의_제출은_서로_기다리지_않는다() throws Exception {
		UUID ownerId = UUID.randomUUID();
		CountDownLatch done = new CountDownLatch(1);
		Thread other = new Thread(() -> queue.inLine(UUID.randomUUID(), FORM_ID, () -> {
			done.countDown();
			return null;
		}));
		queue.inLine(ownerId, FORM_ID, () -> {
			other.start();
			assertThat(await(done)).isTrue();
			return null;
		});
		other.join(10_000);
		assertThat(queue.lineCount()).isZero();
	}

	@Test
	void 실패해도_줄을_풀고_지운다() {
		UUID ownerId = UUID.randomUUID();

		assertThatThrownBy(() -> queue.inLine(ownerId, FORM_ID, () -> {
			throw new IllegalArgumentException("가상 실패");
		})).isInstanceOf(IllegalArgumentException.class);

		assertThat(queue.lineCount()).isZero();
		assertThat(queue.inLine(ownerId, FORM_ID, () -> "다음 요청")).isEqualTo("다음 요청");
	}

	@Test
	void 트랜잭션_안에서는_줄을_기다리지_않고_바로_부른다() {
		UUID ownerId = UUID.randomUUID();
		CountDownLatch done = new CountDownLatch(1);
		// 다른 요청이 줄을 쥐고 있어도, 트랜잭션 안의 호출은 DB 잠금을 쥔 채 기다리지 않도록 줄 밖에서 바로 돈다.
		queue.inLine(ownerId, FORM_ID, () -> {
			Thread inTransaction = new Thread(() -> {
				TransactionSynchronizationManager.setActualTransactionActive(true);
				try {
					queue.inLine(ownerId, FORM_ID, () -> {
						done.countDown();
						return null;
					});
				}
				finally {
					TransactionSynchronizationManager.setActualTransactionActive(false);
				}
			});
			inTransaction.start();
			assertThat(await(done)).isTrue();
			assertThat(queue.waiting(ownerId)).isZero();
			return null;
		});
		assertThat(queue.lineCount()).isZero();
	}

	@Test
	void 상한_안에_차례가_오지_않으면_저장하지_않고_internal_error로_끝나며_줄_정리가_된다() throws Exception {
		SubmitQueue shortQueue = new SubmitQueue(submissions, Duration.ofMillis(200));
		UUID ownerId = UUID.randomUUID();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicBoolean ran = new AtomicBoolean();
		shortQueue.inLine(ownerId, FORM_ID, () -> {
			Thread late = new Thread(() -> {
				try {
					shortQueue.inLine(ownerId, FORM_ID, () -> ran.getAndSet(true));
				}
				catch (Throwable thrown) {
					failure.set(thrown);
				}
			});
			late.start();
			join(late);
			// 잠금을 얻지 못한 요청이 unlock을 부르면 IllegalMonitorStateException이 된다. 그러지 않고 500 코드로 끝난다.
			assertThat(failure.get()).isInstanceOfSatisfying(DomainException.class,
					exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));
			assertThat(ran).isFalse();
			// 빠진 요청의 몫이 줄었다. 남은 것은 줄을 쥔 이 요청뿐이다.
			assertThat(shortQueue.users(ownerId)).isEqualTo(1);
			assertThat(shortQueue.waiting(ownerId)).isZero();
			return null;
		});

		assertThat(shortQueue.lineCount()).isZero();
		assertThat(shortQueue.inLine(ownerId, FORM_ID, () -> "다음 요청")).isEqualTo("다음 요청");
		assertThat(shortQueue.lineCount()).isZero();
	}

	@Test
	void 기다리다_인터럽트되면_인터럽트_상태를_되살리고_internal_error로_끝나며_줄_정리가_된다() throws Exception {
		UUID ownerId = UUID.randomUUID();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		AtomicBoolean interrupted = new AtomicBoolean();
		AtomicBoolean ran = new AtomicBoolean();
		queue.inLine(ownerId, FORM_ID, () -> {
			Thread waiter = new Thread(() -> {
				try {
					queue.inLine(ownerId, FORM_ID, () -> ran.getAndSet(true));
				}
				catch (Throwable thrown) {
					failure.set(thrown);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			waiter.start();
			await(() -> queue.waiting(ownerId) == 1);
			waiter.interrupt();
			join(waiter);
			assertThat(failure.get()).isInstanceOfSatisfying(DomainException.class,
					exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));
			assertThat(interrupted).isTrue();
			assertThat(ran).isFalse();
			assertThat(queue.users(ownerId)).isEqualTo(1);
			return null;
		});

		assertThat(queue.lineCount()).isZero();
	}

	@Test
	void 줄을_쥔_요청이_없을_때_시간_초과로_빠지면_줄이_지워진다() throws Exception {
		SubmitQueue shortQueue = new SubmitQueue(submissions, Duration.ofMillis(200));
		UUID ownerId = UUID.randomUUID();
		CountDownLatch holding = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		Thread holder = new Thread(() -> shortQueue.inLine(ownerId, FORM_ID, () -> {
			holding.countDown();
			return await(release);
		}));
		holder.start();
		assertThat(await(holding)).isTrue();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread late = new Thread(() -> {
			try {
				shortQueue.inLine(ownerId, FORM_ID, () -> null);
			}
			catch (Throwable thrown) {
				failure.set(thrown);
			}
		});
		late.start();
		join(late);
		release.countDown();
		join(holder);

		assertThat(failure.get()).isInstanceOf(DomainException.class);
		assertThat(shortQueue.users(ownerId)).isZero();
		assertThat(shortQueue.lineCount()).isZero();
	}

	@Test
	void 없는_폼이면_줄_없이_제출_판정으로_넘긴다() {
		SubmitCommand command = new SubmitCommand(UUID.randomUUID(), null, 1, List.of(), true, null, null);
		when(submissions.ownerOf(command.formId())).thenReturn(Optional.empty());

		queue.submit(command);

		verify(submissions).submit(command);
		assertThat(queue.lineCount()).isZero();
	}

	@Test
	void 파일_있는_제출은_받은_제작자의_줄에서_저장한다() {
		SubmitCommand command = new SubmitCommand(UUID.randomUUID(), null, 1, List.of(), true, null, null);

		queue.submit(UUID.randomUUID(), command, List.of());

		verify(submissions).submit(command, List.of());
		verify(submissions, never()).ownerOf(command.formId());
	}

	private static void join(Thread thread) {
		try {
			thread.join(10_000);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new AssertionError("기다리다 인터럽트됨", exception);
		}
		assertThat(thread.isAlive()).isFalse();
	}

	private static void await(BooleanSupplier condition) {
		long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (!condition.getAsBoolean()) {
			if (System.nanoTime() > until) {
				throw new AssertionError("시간 안에 성립하지 않았다");
			}
			Thread.onSpinWait();
		}
	}

	private static boolean await(CountDownLatch latch) {
		try {
			return latch.await(10, TimeUnit.SECONDS);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

}
