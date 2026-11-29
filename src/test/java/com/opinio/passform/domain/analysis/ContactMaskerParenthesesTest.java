package com.opinio.passform.domain.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// AC92 보강(#182): 앞자리를 괄호로 감싼 전화번호도 가리고, 숫자만 든 다른 답은 그대로 둔다.
class ContactMaskerParenthesesTest {

	@ParameterizedTest
	@ValueSource(strings = { "(02) 123-4567", "(031)123-4567", "(02)1234-5678", "( 02 ) 1234 5678", "(031) 123.4567",
			"(010)1234-5678", "(010) 1234 5678", "(064)7123456" })
	void 괄호_지역번호_전화번호를_괄호까지_가린다(String phone) {
		assertThat(ContactMasker.mask("연락처 " + phone + " 입니다")).isEqualTo("연락처 [전화번호] 입니다");
	}

	@Test
	void 문장_속_여러_꼴을_함께_가린다() {
		assertThat(ContactMasker.mask("사무실(02) 123-4567, 휴대폰 010-1234-5678, 메일 a@example.com"))
			.isEqualTo("사무실[전화번호], 휴대폰 [전화번호], 메일 [이메일]");
	}

	@ParameterizedTest
	@ValueSource(strings = { "(1) 2) 3) 순서로 했습니다", "(1) 123 (2) 4567", "학번 20261234", "학번 (2026)1234",
			"2026-11-10에 뵙겠습니다", "(2026.11.10) 면접", "(3) 1234-5678개", "참석자 (300) 명", "(0) 123-4567",
			"(12) 345-6789", "괄호 (02) 만 있음" })
	void 연락처가_아닌_숫자는_두다(String text) {
		assertThat(ContactMasker.mask(text)).isEqualTo(text);
	}

}
