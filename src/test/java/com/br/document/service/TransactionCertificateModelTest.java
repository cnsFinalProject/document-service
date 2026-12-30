package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.document.entity.TransferKind;
import com.br.document.service.TransactionCertificate.Transfer;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TransactionCertificateModelTest {

    private static final Transfer DISBURSE = new Transfer(TransferKind.DISBURSE, null, "박도윤", "이하린", 300_000L,
            // 한국 시각으로는 자정을 넘긴다
            Instant.parse("2026-11-19T14:59:58Z"), Instant.parse("2026-11-19T15:00:01Z"),
            "T990000001U000000001", "T990000001U000000002");
    private static final Transfer FIRST = repay("1", 100_000L);
    private static final Transfer SECOND = repay("2-1", 200_000L);

    @Test
    void 숫자와_시각을_글자로_바꾸고_합계와_문서번호를_계산한다() {
        assertThat(TransactionCertificateModel.from(certificate("L-20261119-0042-2", List.of(DISBURSE, FIRST, SECOND))))
                .isEqualTo(new TransactionCertificateModel(
                        "H-20261119-0042",
                        "L-20261119-0042 (최종 차용증 L-20261119-0042-2)",
                        "박도윤",
                        "이하린",
                        List.of(
                                new TransactionCertificateModel.Transfer("대여", "박도윤", "이하린", "300,000원",
                                        "2026-11-19 23:59:58", "2026-11-20 00:00:01",
                                        "T990000001U000000001", "T990000001U000000002"),
                                new TransactionCertificateModel.Transfer("1회차 변제", "이하린", "박도윤", "100,000원",
                                        "2026-12-31 10:20:11", "2026-12-31 10:20:13",
                                        "T990000001U000000003", "T990000001U000000004"),
                                new TransactionCertificateModel.Transfer("2-1회차 변제", "이하린", "박도윤", "200,000원",
                                        "2026-12-31 10:20:11", "2026-12-31 10:20:13",
                                        "T990000001U000000003", "T990000001U000000004")),
                        "300,000원",
                        "300,000원",
                        "0원",
                        "2027년 3월 1일",
                        "2027-03-01 00:30:40"));
    }

    @Test
    void 일정을_바꾼_적이_없으면_대상_약속에_약속_번호만_적는다() {
        assertThat(TransactionCertificateModel.from(certificate("L-20261119-0042", List.of(DISBURSE, FIRST, SECOND)))
                .targetContract()).isEqualTo("L-20261119-0042");
    }

    @ParameterizedTest
    @MethodSource
    void 대여_송금이_한_건이_아니거나_변제_합계와_다르면_만들지_않는다(List<Transfer> transfers) {
        assertThatThrownBy(() -> certificate("L-20261119-0042", transfers))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("L-20261119-0042")
                .hasMessageNotContainingAny("박도윤", "이하린");
    }

    static Stream<List<Transfer>> 대여_송금이_한_건이_아니거나_변제_합계와_다르면_만들지_않는다() {
        return Stream.of(
                List.of(),
                List.of(FIRST, SECOND),
                List.of(DISBURSE, FIRST),
                List.of(DISBURSE, FIRST, SECOND, repay("3", 1L)),
                // 합계는 같지만 대여 송금이 두 건이다
                List.of(DISBURSE, DISBURSE, FIRST, SECOND, repay("3", 300_000L)));
    }

    private static TransactionCertificate certificate(String lastContractNo, List<Transfer> transfers) {
        return new TransactionCertificate(lastContractNo, transfers, Instant.parse("2027-02-28T15:30:40Z"));
    }

    private static Transfer repay(String label, long amount) {
        return new Transfer(TransferKind.REPAY, label, "이하린", "박도윤", amount,
                Instant.parse("2026-12-31T01:20:11Z"), Instant.parse("2026-12-31T01:20:13Z"),
                "T990000001U000000003", "T990000001U000000004");
    }
}
