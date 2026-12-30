package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentTextTest {

    @Test
    void 시각은_한국_시각과_한국_날짜로_적는다() {
        assertThat(DocumentText.dateTime(Instant.parse("2027-01-31T15:03:05.999Z"))).isEqualTo("2027-02-01 00:03:05");
        assertThat(DocumentText.date(Instant.parse("2027-01-31T15:03:05Z"))).isEqualTo("2027년 2월 1일");
    }

    @ParameterizedTest
    @CsvSource({
            "1, 일",
            "10, 일십",
            "9999, 구천구백구십구",
            "10000, 일만",
            "10001, 일만 일",
            "100000, 일십만",
            "300000, 삼십만",
            "1010000, 일백일만",
            "1110000, 일백일십일만",
            "1234567, 일백이십삼만 사천오백육십칠",
            "10000000, 일천만",
            "100000000, 일억",
            "100010000, 일억 일만"
    })
    void 금액을_한글로_적을_때_일을_모두_적고_만_단위에서_띄어_쓴다(long amount, String korean) {
        assertThat(DocumentText.inKorean(amount)).isEqualTo(korean);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -70_000})
    void 금액이_1원보다_작으면_한글로_적지_않는다(long amount) {
        assertThatThrownBy(() -> DocumentText.inKorean(amount)).isInstanceOf(IllegalArgumentException.class);
    }
}
