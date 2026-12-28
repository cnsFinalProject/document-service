package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import com.br.document.entity.DocumentKind;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

/** DB 없이 양식 엔진만 띄워 차용증 양식(templates/pdf/loan-note.html)을 PDF로 만들고 다시 읽는다 */
@SpringBootTest(classes = PdfRenderer.class, webEnvironment = WebEnvironment.NONE)
@ImportAutoConfiguration(ThymeleafAutoConfiguration.class)
class LoanNotePdfTest {

    @Autowired
    private PdfRenderer pdfRenderer;

    // 값이 빠져도 오류 없이 빈칸이 되는 자리가 있어 일부가 아니라 전문을 비교한다.
    // 줄바꿈을 띄어쓰기 하나로 보고 비교하므로 단어 중간에서 줄이 바뀌어도 실패한다
    @Test
    void 차용증_전문이_빠진_값_없이_PDF에_찍힌다() throws IOException {
        List<String> pages = render(List.of(
                new Installment("1", LocalDate.of(2026, 12, 31), 100_000L),
                new Installment("2-1", LocalDate.of(2027, 1, 31), 200_000L)));

        assertThat(String.join("", pages).replaceAll("문서번호 L-20261119-0042\\s+\\d/\\d", ""))
                .isEqualToNormalizingWhitespace("""
                        차 용 증
                        금전소비대차계약서
                        문서번호 L-20261119-0042
                        당사자
                        구분 성명 생년월일 휴대폰 번호 본인확인
                        채권자(빌려주는 사람) 박도윤 1998년 4월 12일 010-0000-1111 휴대폰 본인인증 완료
                        채무자(빌리는 사람) 이하린 2001년 9월 3일 010-0000-2222 휴대폰 본인인증 완료
                        채권자와 채무자는 다음과 같이 금전소비대차계약을 체결한다.
                        제1조 (차용금과 지급)
                        1. 채권자는 채무자에게 금 삼십만 원정(₩300,000)을 빌려주고, 채무자는 이를 빌린다.
                        2. 이 계약의 이자는 없다.
                        3. 채권자는 계약일부터 24시간 안에 바로바로 앱의 송금 기능으로 위 금액을 채무자 본인 명의의 주계좌로 보낸다. 위 금액이 채무자의 주계좌에 입금된 날을 차용일로 한다.
                        제2조 (변제 방법)
                        1. 채무자는 아래 일정에 따라 바로바로 앱의 상환 기능으로 채권자 본인 명의의 주계좌에 갚는다.
                        회차 상환일 금액
                        1회차 2026년 12월 31일 100,000원
                        2-1회차 2027년 1월 31일 200,000원
                        합계 300,000원
                        2. 채무자는 각 회차의 금액을 한 번에 갚는다.
                        3. 회차의 금액이 채권자의 주계좌에 입금되면 그 회차는 변제된 것으로 하며, 바로바로는 회차마다 영수증을 발급한다.
                        제3조 (기한 전 변제와 일정 변경)
                        1. 채무자는 상환일 전에 미리 갚을 수 없다.
                        2. 상환 일정은 바로바로 앱의 변경 요청(회차 나누기, 상환일 미루기)에 상대방이 동의한 경우에만 바꿀 수 있다. 변경은 이 계약에 대하여 3회까지 할 수 있으며, 수수료는 없다.
                        3. 상환 일정이 바뀌면 바뀐 일정으로 이 차용증을 대체하는 새 차용증을 작성하고, 채권자와 채무자가 다시 서명한다.
                        제4조 (전자문서와 전자서명)
                        1. 이 계약은 전자문서로 작성한다.
                        2. 채권자와 채무자는 이 차용증에 한 전자서명을 서명 또는 기명날인에 갈음하는 것으로 합의한다.
                        3. 서명된 이 차용증은 변경할 수 없도록 보관되며, 채권자와 채무자는 바로바로 앱에서 언제든지 열람하고 내려받을 수 있다.
                        제5조 (체결 방식)
                        채권자와 채무자는 바로바로 앱에서 위 조건에 합의하였고, 각자의 기기에서 이 차용증 전문을 확인한 뒤 휴대폰 본인인증을 거쳐 서명하였다. 두 사람의 서명이 모두 끝난 날을 계약일로 한다.
                        안내
                        1. 상환일까지 갚지 않으면 지연손해금은 법이 정한 바에 따릅니다.
                        2. 영수증, 완납 확인서, 거래 내역 증명서는 바로바로 앱에서 무료로 바로 발급받을 수 있습니다.
                        3. 이 차용증은 공정증서가 아니므로, 이것만으로 강제집행을 할 수는 없습니다.
                        계약일 20 년 월 일 (두 사람 서명이 모두 끝난 날)
                        구분 성명 서명 서명 일시
                        채무자 이하린
                        채권자 박도윤
                        """);
    }

    @Test
    void 회차가_많으면_쪽마다_표_머리와_꼬리_줄을_다시_찍는다() throws IOException {
        List<String> pages = render(installments(60));

        assertThat(pages).hasSizeGreaterThan(2);
        for (int i = 0; i < pages.size(); i++) {
            assertThat(pages.get(i)).containsPattern(
                    "문서번호 L-20261119-0042\\s+" + (i + 1) + "/" + pages.size());
        }
        assertThat(pages).filteredOn(page -> page.contains("회차 2026년"))
                .hasSizeGreaterThan(1)
                .allSatisfy(page -> assertThat(page).contains("회차 상환일 금액"));
    }

    // 회차를 하나씩 늘리면 서명 표가 쪽 끝을 지나간다
    @Test
    void 계약일과_서명_표는_어디에_오든_한_쪽에_모여_있다() throws IOException {
        for (int count = 1; count <= 25; count++) {
            assertThat(render(installments(count)).getLast())
                    .as("회차 %d개", count)
                    .contains("계약일", "채무자 이하린", "채권자 박도윤");
        }
    }

    // user의 실명은 50자까지다
    @Test
    void 띄어쓰기_없는_긴_이름이_와도_옆_칸이_쪼개지거나_여백을_넘지_않는다() throws IOException {
        byte[] pdf = pdf("가".repeat(50), installments(1));

        assertThat(read(pdf).getFirst()).contains("1998년 4월 12일", "010-0000-1111", "휴대폰 본인인증 완료");
        List<Float> rightEnds = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition text) {
                    rightEnds.add(text.getXDirAdj() + text.getWidthDirAdj());
                }
            }.getText(document);
        }
        float pageWidth = PDRectangle.A4.getWidth();
        float margin = 20 / 25.4f * 72;
        assertThat(rightEnds).isNotEmpty().allMatch(x -> x <= pageWidth - margin + 0.5f);
    }

    private static List<Installment> installments(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(n -> new Installment(String.valueOf(n), LocalDate.of(2026, 12, 31), 5_000L))
                .toList();
    }

    private byte[] pdf(String lenderName, List<Installment> installments) {
        LoanNote note = LoanNote.from(new OriginalDocumentRequest(
                42L, "L-20261119-0042", 1, DocumentKind.ORIGINAL, 7L,
                new Parties(
                        new Party(11L, lenderName, LocalDate.of(1998, 4, 12), "010-0000-1111"),
                        new Party(12L, "이하린", LocalDate.of(2001, 9, 3), "010-0000-2222")),
                new Terms(300_000L, installments)));
        return pdfRenderer.render("pdf/loan-note", Map.of("note", LoanNoteModel.from(note)));
    }

    private List<String> render(List<Installment> installments) throws IOException {
        return read(pdf("박도윤", installments));
    }

    private static List<String> read(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<String> pages = new ArrayList<>();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                pages.add(stripper.getText(document));
            }
            return pages;
        }
    }
}
