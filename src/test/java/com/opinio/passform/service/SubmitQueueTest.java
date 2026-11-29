package com.opinio.passform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// #183: 제작자별 제출 줄. 저장소 없이 줄의 성질만 본다(연결 점유와 인원은 SubmitQueueDatabaseTest).
class SubmitQueueTest {

	private final SubmissionService submissions = mock(SubmissionService.class);

	private final SubmitQueue queue = new SubmitQueue(submissions);

	@Test
	void 먼저_기다린_요청부터_차례로_처리하고_끝나면_줄을_지운다() throws Exception {
		UUID ownerId = UUID.randomUUID();
		List<Integer> order = new CopyOnWriteArrayList<>();
		List<Thread> waiters = new ArrayList<>();
		queue.inLine(ownerId, () -> {
			for (int i = 0; i < 5; i++) {
				int number = i;
				Thread waiter = new Thread(() -> queue.inLine(ownerId, () -> order.add(number)));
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
		Thread other = new Thread(() -> queue.inLine(UUID.randomUUID(), () -> {
			done.countDown();
			return null;
		}));
		queue.inLine(ownerId, () -> {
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

		assertThatThrownBy(() -> queue.inLine(ownerId, () -> {
			throw new IllegalArgumentException("가상 실패");
		})).isInstanceOf(IllegalArgumentException.class);

		assertThat(queue.lineCount()).isZero();
		assertThat(queue.inLine(ownerId, () -> "다음 요청")).isEqualTo("다음 요청");
	}

	@Test
	void 트랜잭션_안에서는_줄을_기다리지_않고_바로_부른다() {
		UUID ownerId = UUID.randomUUID();
		CountDownLatch done = new CountDownLatch(1);
		// 다른 요청이 줄을 쥐고 있어도, 트랜잭션 안의 호출은 DB 잠금을 쥔 채 기다리지 않도록 줄 밖에서 바로 돈다.
		queue.inLine(ownerId, () -> {
			Thread inTransaction = new Thread(() -> {
				TransactionSynchronizationManager.setActualTransactionActive(true);
				try {
					queue.inLine(ownerId, () -> {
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
