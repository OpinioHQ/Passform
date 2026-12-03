package com.opinio.passform.domain.analysis;

import java.util.regex.Pattern;

// 외부로 보내는 단답·장문 답 속 전화번호·이메일을 가린다(SPEC 344행, AC92). 하이픈·공백·점 유무와 관계없이 가린다.
public final class ContactMasker {

	private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");

	// 구분자는 하이픈·점·공백을 여러 글자 섞어 쓸 수 있다.
	private static final String SEPARATOR = "[-.\\s]*";

	// 휴대전화 01X, 지역번호 02·0NN 전화, 국가번호 +82 뒤의 휴대전화·지역번호다. +가 없는 82는 휴대전화만 본다.
	// 앞자리를 괄호로 감싼 꼴("(02) 123-4567", "(031)123-4567", "(010)1234-5678")도 괄호까지 가린다.
	// 괄호 안은 0으로 시작하는 앞자리만 보므로 "(1) 2) 3)" 같은 번호 매기기는 가리지 않는다.
	private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+82" + SEPARATOR
			+ "0?(?:1[016789]|[2-9][0-9]?)|82" + SEPARATOR + "1[016789]|01[016789]|0[2-9][0-9]?"
			+ "|\\(\\s*(?:01[016789]|0[2-9][0-9]?)\\s*\\))" + SEPARATOR + "[0-9]{3,4}" + SEPARATOR + "[0-9]{4}(?![0-9])");

	private ContactMasker() {
	}

	public static String mask(String text) {
		String withoutEmail = EMAIL.matcher(text).replaceAll("[이메일]");
		return PHONE.matcher(withoutEmail).replaceAll("[전화번호]");
	}

}
