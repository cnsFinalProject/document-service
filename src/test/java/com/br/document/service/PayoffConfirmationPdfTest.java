package com.br.document.service;

import static com.br.document.service.PdfTestSupport.assertInsideRightMargin;
import static com.br.document.service.PdfTestSupport.pages;
import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.service.PayoffConfirmation.Installment;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

/** DB 없이 양식 엔진만 띄워 완납 확인서 양식(templates/pdf/payoff-confirmation.html)을 PDF로 만들고 다시 읽는다 */
@SpringBootTest(classes = PdfRenderer.class, webEnvironment = WebEnvironment.NONE)
@ImportAutoConfiguration(ThymeleafAutoConfiguration.class)
class PayoffConfirmationPdfTest {

    private static final Instant PAID_OFF = Instant.parse("2027-02-28T00:30:15Z");
    private static final List<Installment> STORY = List.of(
            // 한국 시각으로는 다음 날인 0시 10분
            new Installment("1", Instant.parse("2026-12-30T15:10:00Z"), 100_000L),
            new Installment("2-1", Instant.parse("2027-01-31T00:14:22Z"), 70_000L),
            new Installment("2-2", Instant.parse("2027-02-14T09:40:07Z"), 30_000L),
            new Installment("3", PAID_OFF, 100_000L));

    @Autowired
    private PdfRenderer pdfRenderer;

    @Test
    void 완납_확인서_전문이_빠진_값_없이_PDF에_찍힌다() throws IOException {
        assertThat(String.join("", pages(pdf("L-20261119-0042-2", "박도윤", 300_000L, STORY))))
                .isEqualToNormalizingWhitespace("""
                        완 납 확 인 서
                        확인서 번호 P-20261119-0042
                        항목 내용
                        대상 약속 L-20261119-0042 (최종 차용증 L-20261119-0042-2)
                        채권자(빌려준 사람) 박도윤
                        채무자(빌린 사람) 이하린
                        차용일 2026년 11월 19일
                        완납일 2027년 2월 28일 (최종 입금 확인 2027-02-28 09:30:15)
                        차용금 금 삼십만 원정 (₩300,000), 이자 없음
                        변제 합계 금 삼십만 원정 (₩300,000)
                        남은 금액 0원
                        변제 내역
                        회차 변제일 금액 영수증 번호
                        1회차 2026년 12월 31일 100,000원 R-20261119-0042-1
                        2-1회차 2027년 1월 31일 70,000원 R-20261119-0042-2-1
                        2-2회차 2027년 2월 14일 30,000원 R-20261119-0042-2-2
                        3회차 2027년 2월 28일 100,000원 R-20261119-0042-3
                        합계 300,000원
                        바로바로의 이체 기록상, 위 약속의 차용증(대체된 차용증을 포함한다)에 적힌 차용금 전액이 채권자에게 입금되었음을 확인합니다.
                        2027년 2월 28일
                        바로바로
                        발급 2027-02-28 09:30:40 · 바로바로 · 확인서 번호 P-20261119-0042 1/1
                        """);
    }

    @Test
    void 회차가_많으면_쪽마다_표_머리와_꼬리_줄을_다시_찍는다() throws IOException {
        List<String> pages = pages(pdf("L-20261119-0042", "박도윤", 300_000L, installments(60)));

        assertThat(pages).hasSizeGreaterThan(1);
        for (int i = 0; i < pages.size(); i++) {
            assertThat(pages.get(i)).containsPattern("확인서 번호 P-20261119-0042\\s+" + (i + 1) + "/" + pages.size());
        }
        assertThat(pages).filteredOn(page -> page.contains("회차 2027년"))
                .hasSizeGreaterThan(1)
                .allSatisfy(page -> assertThat(page).contains("회차 변제일 금액 영수증 번호"));
    }

    // 회차를 하나씩 늘리면 확인 문구와 발급일이 쪽 끝을 지나간다
    @Test
    void 회차가_몇_개든_확인_문구와_발급일이_마지막_쪽에_함께_있다() throws IOException {
        for (int count = 1; count <= 60; count++) {
            byte[] pdf = pdf("L-20261119-0042", "박도윤", count * 5_000L, installments(count));
            assertThat(pages(pdf).getLast())
                    .as("회차 %d개", count)
                    .contains("바로바로의 이체 기록상")
                    .containsPattern("입금되었음을 확인합니다\\.\\s+2027년 2월 28일\\s+바로바로\\s");
        }
    }

    @Test
    void 띄어쓰기_없는_긴_이름이_와도_여백을_넘지_않는다() throws IOException {
        assertInsideRightMargin(pdf("L-20261119-0042-2", "가".repeat(50), 300_000L, STORY));
    }

    private static List<Installment> installments(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(n -> new Installment(String.valueOf(n), PAID_OFF, 5_000L))
                .toList();
    }

    private byte[] pdf(String lastContractNo, String lenderName, long principal, List<Installment> installments) {
        PayoffConfirmation confirmation = new PayoffConfirmation(
                lastContractNo, lenderName, "이하린",
                Instant.parse("2026-11-19T10:05:04Z"), PAID_OFF, principal, principal, installments,
                Instant.parse("2027-02-28T00:30:40Z"));
        return pdfRenderer.render("pdf/payoff-confirmation", Map.of("doc", PayoffConfirmationModel.from(confirmation)));
    }
}
