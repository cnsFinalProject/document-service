package com.br.document.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 문서에 찍는 날짜, 시각, 금액 글자 */
final class DocumentText {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy년 M월 d일");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String DIGITS = "일이삼사오육칠팔구";
    private static final String[] PLACES = {"", "십", "백", "천"};
    private static final String[] GROUPS = {"", "만", "억", "조"};

    private DocumentText() {
    }

    static String date(LocalDate date) {
        return date.format(DATE);
    }

    /** 한국 날짜로 적는다 */
    static String date(Instant instant) {
        return date(LocalDate.ofInstant(instant, KST));
    }

    /** 한국 시각으로 적는다 */
    static String dateTime(Instant instant) {
        return instant.atZone(KST).format(DATE_TIME);
    }

    static String withComma(long amount) {
        return String.format(Locale.KOREA, "%,d", amount);
    }

    // 앞뒤에 글자를 끼워 금액을 바꾸지 못하게 「일십만」처럼 일을 모두 적고, 만 단위에서 띄어 쓴다
    static String inKorean(long amount) {
        if (amount < 1) {
            throw new IllegalArgumentException("한글로 적을 금액은 1원 이상이어야 한다: " + amount);
        }
        StringBuilder text = new StringBuilder();
        String digits = Long.toString(amount);
        boolean groupHasDigit = false;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(i) - '0';
            int place = digits.length() - 1 - i;
            if (digit > 0) {
                text.append(DIGITS.charAt(digit - 1)).append(PLACES[place % 4]);
                groupHasDigit = true;
            }
            if (place % 4 == 0 && groupHasDigit) {
                text.append(GROUPS[place / 4]).append(' ');
                groupHasDigit = false;
            }
        }
        return text.toString().strip();
    }
}
