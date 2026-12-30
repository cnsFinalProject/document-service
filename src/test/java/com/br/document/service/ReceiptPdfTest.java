package com.br.document.service;

import static com.br.document.service.PdfTestSupport.assertInsideRightMargin;
import static com.br.document.service.PdfTestSupport.pages;
import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.event.RepaymentRecordedEvent;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

@SpringBootTest(classes = PdfRenderer.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ImportAutoConfiguration(ThymeleafAutoConfiguration.class)
class ReceiptPdfTest {

    @Autowired
    private PdfRenderer pdfRenderer;

    @Test
    void 새_차용증의_나눈_회차를_갚은_영수증() throws IOException {
        byte[] pdf = pdf("박도윤", "L-20261119-0042-2", "2-1", 70_000L, 130_000L, 2);

        assertThat(String.join("", pages(pdf))).isEqualToNormalizingNewlines("""
                영 수 증
                영수증 번호 R-20261119-0042-2-1
                항목 내용
                차용증 번호 L-20261119-0042-2
                채권자(받은 사람) 박도윤
                채무자(갚은 사람) 이하린
                회차 2-1회차
                상환일 2027년 1월 31일
                변제 일시 2027-02-01 00:03:05
                변제 금액 금 칠만 원정 (₩70,000)
                남은 금액 130,000원 (남은 회차 2회)
                출금 거래번호 T990000001U000000001
                입금 거래번호 T990000001U000000002
                위 금액이 차용증 L-20261119-0042-2의 2-1회차 원금 변제금으로 채권자 본인 명의 주계좌에
                입금되었음을 확인합니다.
                바로바로가 이체 완료를 확인하여 발급하였습니다.
                발급 2027-02-01 00:03:09 · 바로바로 · 영수증 번호 R-20261119-0042-2-1 1/1
                """);
    }

    @Test
    void 마지막_회차는_남은_돈과_회차를_0으로_적는다() throws IOException {
        assertThat(pages(pdf("박도윤", "L-20261119-0042", "4", 50_000L, 0L, 0)).getFirst()).contains("남은 금액 0원 (남은 회차 0회)");
    }

    @Test
    void 이름이_50자여도_한_쪽이고_오른쪽_여백을_넘지_않는다() throws IOException {
        byte[] pdf = pdf("가".repeat(50), "L-20261119-0042", "1", 100_000L, 0L, 0);

        assertThat(pages(pdf)).hasSize(1);
        assertInsideRightMargin(pdf);
    }

    private byte[] pdf(String lenderName, String contractNo, String label, long amount, long remainingAfter,
            int remainingInstallments) {
        RepaymentRecordedEvent event = new RepaymentRecordedEvent(
                42L, contractNo, 421L, label, LocalDate.of(2027, 1, 31), amount, remainingAfter, remainingInstallments,
                Instant.parse("2027-01-31T15:03:05Z"), 7L, "TR-TEST-1", "T990000001U000000001", "T990000001U000000002");
        return pdfRenderer.render("pdf/receipt", Map.of(
                "receipt", ReceiptModel.from(event, lenderName, "이하린", Instant.parse("2027-01-31T15:03:09Z"))));
    }
}
