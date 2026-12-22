package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

/** DB 없이 양식 엔진만 띄워 시험용 양식(templates/pdf/sample.html)을 PDF로 만든다 */
@SpringBootTest(classes = PdfRenderer.class, webEnvironment = WebEnvironment.NONE)
@ImportAutoConfiguration(ThymeleafAutoConfiguration.class)
class PdfRendererTest {

    @Autowired
    private PdfRenderer pdfRenderer;

    @Test
    void 만든_PDF에서_채운_값과_한글을_그대로_다시_읽는다() throws IOException {
        // 드문 글자와 HTML 기호가 든 이름도 깨지거나 태그로 바뀌지 않아야 한다
        byte[] pdf = render("남궁뷁 <b>&");

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(document)).contains(
                    "차용증",
                    "빌린 사람 남궁뷁 <b>&",
                    "금 삼십만 원정 (₩300,000)",
                    "1회차 2026년 12월 25일",
                    "2회차 2027년 1월 25일");
        }
    }

    @Test
    void 나눔명조_보통과_굵은_글꼴이_PDF_안에_담긴다() throws IOException {
        try (PDDocument document = Loader.loadPDF(render("홍길동"))) {
            PDResources resources = document.getPage(0).getResources();
            List<PDFont> fonts = new ArrayList<>();
            for (COSName name : resources.getFontNames()) {
                fonts.add(resources.getFont(name));
            }

            assertThat(fonts).allMatch(PDFont::isEmbedded);
            // 앞에 붙는 여섯 글자는 쓴 글자만 담았다는 표시다(예: AZSHJC+NanumMyeongjo)
            assertThat(fonts).extracting(font -> font.getName().replaceFirst("^[A-Z]{6}\\+", ""))
                    .containsExactlyInAnyOrder("NanumMyeongjo", "NanumMyeongjoBold");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"金길동", "길동😀", "José", "길\u0001동"})
    void 글꼴에_없는_글자가_있으면_PDF를_만들지_않고_값을_메시지에_남기지_않는다(String borrowerName) {
        assertThatThrownBy(() -> render(borrowerName))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("글꼴에 없는 글자가 있어 PDF를 만들지 않는다: pdf/sample");
    }

    private byte[] render(String borrowerName) {
        return pdfRenderer.render("pdf/sample", Map.of(
                "borrowerName", borrowerName,
                "repayDates", List.of("2026년 12월 25일", "2027년 1월 25일")));
    }
}
