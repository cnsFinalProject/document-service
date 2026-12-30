package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/** 만든 PDF를 다시 읽어 확인한다. 문서마다 있는 양식 테스트가 함께 쓴다 */
final class PdfTestSupport {

    private PdfTestSupport() {
    }

    /** 쪽마다 찍힌 글자. 화면에 보이는 순서다 */
    static List<String> pages(byte[] pdf) throws IOException {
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

    /** 여백은 templates/pdf/style.html의 20mm다 */
    static void assertInsideRightMargin(byte[] pdf) throws IOException {
        List<Float> rightEnds = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition text) {
                    rightEnds.add(text.getXDirAdj() + text.getWidthDirAdj());
                }
            }.getText(document);
        }
        float margin = 20 / 25.4f * 72;
        assertThat(rightEnds).isNotEmpty().allMatch(x -> x <= PDRectangle.A4.getWidth() - margin + 0.5f);
    }
}
