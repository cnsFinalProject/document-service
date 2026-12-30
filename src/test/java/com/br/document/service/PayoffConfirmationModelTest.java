package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.document.service.PayoffConfirmation.Installment;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PayoffConfirmationModelTest {

    // 한국 시각으로는 다음 날인 0시 5분
    private static final Instant DISBURSED = Instant.parse("2026-11-18T15:05:04Z");
    private static final Instant PAID_OFF = Instant.parse("2027-02-28T00:30:15Z");
    private static final List<Installment> INSTALLMENTS = List.of(
            // 한국 시각으로는 다음 날인 0시 10분
            new Installment("1", Instant.parse("2026-12-30T15:10:00Z"), 100_000L),
            new Installment("2-1", PAID_OFF, 200_000L));

    @Test
    void 숫자와_시각을_한국_날짜와_금액_글자로_바꾸고_문서번호를_계산한다() {
        assertThat(PayoffConfirmationModel.from(confirmation("L-20261119-0042-2", 300_000L, 300_000L)))
                .isEqualTo(new PayoffConfirmationModel(
                        "P-20261119-0042",
                        "L-20261119-0042 (최종 차용증 L-20261119-0042-2)",
                        "박도윤",
                        "이하린",
                        "2026년 11월 19일",
                        "2027년 2월 28일 (최종 입금 확인 2027-02-28 09:30:15)",
                        "금 삼십만 원정 (₩300,000)",
                        "금 삼십만 원정 (₩300,000)",
                        List.of(
                                new PayoffConfirmationModel.Installment(
                                        "1", "2026년 12월 31일", "100,000", "R-20261119-0042-1"),
                                new PayoffConfirmationModel.Installment(
                                        "2-1", "2027년 2월 28일", "200,000", "R-20261119-0042-2-1")),
                        "300,000",
                        "2027-03-01 00:00:40",
                        "2027년 3월 1일"));
    }

    @Test
    void 일정을_바꾼_적이_없으면_대상_약속에_약속_번호만_적는다() {
        assertThat(PayoffConfirmationModel.from(confirmation("L-20261119-0042", 300_000L, 300_000L)).targetContract())
                .isEqualTo("L-20261119-0042");
    }

    @ParameterizedTest
    @CsvSource({"300001, 300000", "300000, 299999", "299999, 299999"})
    void 빌린_돈과_갚은_돈과_회차_합계가_하나라도_다르면_만들지_않는다(long principal, long paidTotal) {
        assertThatThrownBy(() -> confirmation("L-20261119-0042", principal, paidTotal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("L-20261119-0042")
                .hasMessageNotContainingAny("박도윤", "이하린");
    }

    private static PayoffConfirmation confirmation(String lastContractNo, long principal, long paidTotal) {
        return new PayoffConfirmation(
                lastContractNo, "박도윤", "이하린", DISBURSED, PAID_OFF,
                principal, paidTotal, INSTALLMENTS, Instant.parse("2027-02-28T15:00:40Z"));
    }
}
