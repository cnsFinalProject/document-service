package com.br.document.service;

import static com.br.document.service.PdfTestSupport.assertInsideRightMargin;
import static com.br.document.service.PdfTestSupport.pages;
import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.entity.TransferKind;
import com.br.document.service.TransactionCertificate.Transfer;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

@SpringBootTest(classes = PdfRenderer.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ImportAutoConfiguration(ThymeleafAutoConfiguration.class)
class TransactionCertificatePdfTest {

    @Autowired
    private PdfRenderer pdfRenderer;

    @Test
    void 일정을_바꾼_약속의_증명서() throws IOException {
        byte[] pdf = pdf("박도윤", List.of("1", "2-1"), 150_000L);

        assertThat(String.join("", pages(pdf))).isEqualToNormalizingNewlines("""
                거 래 내 역 증 명 서
                증명서 번호 H-20261119-0042
                대상 약속 L-20261119-0042 (최종 차용증 L-20261119-0042-2)
                채권자(빌려준 사람) 박도윤
                채무자(빌린 사람) 이하린
                송금 내역
                보낸 사람 출금 일시 출금 거래번호\s
                구분 금액
                → 받은 사람 입금 일시 입금 거래번호
                박도윤 2026-11-19 19:05:02 T990000001U000000001\s
                대여 300,000원
                → 이하린 2026-11-19 19:05:04 T990000001U000000002
                이하린 2026-12-31 10:20:11 T990000001U000000003\s
                1회차 변제 150,000원
                → 박도윤 2026-12-31 10:20:13 T990000001U000000004
                이하린 2026-12-31 10:20:11 T990000001U000000003\s
                2-1회차 변제 150,000원
                → 박도윤 2026-12-31 10:20:13 T990000001U000000004
                합계
                대여 금액 300,000원
                변제 합계 300,000원
                남은 금액 0원
                수수료 0원
                바로바로의 이체 기록상 위와 같이 송금되었음을 확인합니다. 송금은 바로바로를 거쳐 채권자와 채무자
                본인 명의의 주계좌 사이에서 이루어졌습니다. 각자의 은행 거래내역에는 상대방이 바로바로로
                표시됩니다.
                2027년 2월 28일\s
                바로바로
                발급 2027-02-28 09:30:40 · 바로바로 · 증명서 번호 H-20261119-0042 1/1
                """);
    }

    // 이름이 한 줄에 들어가면 6건까지 한 쪽, 7건부터 두 쪽, 26건부터 세 쪽이다
    @ParameterizedTest
    @ValueSource(ints = {6, 7, 8, 25, 26})
    void 송금이_많으면_표_머리를_다시_찍고_합계부터_발급일까지_한_쪽에_모은다(int repayments) throws IOException {
        List<String> labels = new ArrayList<>();
        for (int i = 1; i <= repayments; i++) {
            labels.add(String.valueOf(i));
        }

        List<String> pages = pages(pdf("박도윤", labels, 10_000L));

        assertThat(pages).hasSize(repayments <= 6 ? 1 : repayments <= 25 ? 2 : 3);
        assertThat(pages.getLast()).contains("대여 금액", "변제 합계", "이체 기록상", "2027년 2월 28일");
        assertThat(pages).filteredOn(page -> page.contains("회차 변제")).allMatch(page -> page.contains("출금 거래번호"));
    }

    @Test
    void 이름이_50자이고_금액이_1천만_원이어도_오른쪽_여백을_넘지_않는다() throws IOException {
        assertInsideRightMargin(pdf("가".repeat(50), List.of("12-1-1"), 10_000_000L));
    }

    private byte[] pdf(String lenderName, List<String> labels, long amount) {
        List<Transfer> transfers = new ArrayList<>();
        transfers.add(new Transfer(TransferKind.DISBURSE, null, lenderName, "이하린", amount * labels.size(),
                Instant.parse("2026-11-19T10:05:02Z"), Instant.parse("2026-11-19T10:05:04Z"),
                "T990000001U000000001", "T990000001U000000002"));
        for (String label : labels) {
            transfers.add(new Transfer(TransferKind.REPAY, label, "이하린", lenderName, amount,
                    Instant.parse("2026-12-31T01:20:11Z"), Instant.parse("2026-12-31T01:20:13Z"),
                    "T990000001U000000003", "T990000001U000000004"));
        }
        return pdfRenderer.render("pdf/transaction-certificate", Map.of("certificate", TransactionCertificateModel.from(
                new TransactionCertificate("L-20261119-0042-2", transfers, Instant.parse("2027-02-28T00:30:40Z")))));
    }
}
