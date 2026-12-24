package com.br.document.service;

import com.openhtmltopdf.extend.FSTextBreaker;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * HTML 양식에 값을 채워 PDF로 바꾼다. 양식은 CSS에서 font-family: NanumMyeongjo를 쓴다.
 * 값은 문자열로 다 만들어서 넘긴다. 양식 안에서 숫자나 날짜로 바꾸다 실패하면 그 값이 로그에 찍힌다.
 */
@Component
@RequiredArgsConstructor
public class PdfRenderer {

    private static final String FONT_FAMILY = "NanumMyeongjo";

    // 굵은 글꼴에도 같은 글자가 들어 있어 보통 글꼴만 본다
    private static final CmapLookup GLYPHS = loadGlyphs();

    private final ITemplateEngine templateEngine;

    /**
     * @param template templates 아래 경로. 확장자는 뺀다(예: pdf/loan-note)
     */
    public byte[] render(String template, Map<String, Object> model) {
        String html = templateEngine.process(template, new Context(null, model));
        requireDrawable(html, template);
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        try {
            new PdfRendererBuilder()
                    .useFont(() -> font("NanumMyeongjo-Regular.ttf"), FONT_FAMILY, 400, FontStyle.NORMAL, true)
                    .useFont(() -> font("NanumMyeongjo-Bold.ttf"), FONT_FAMILY, 700, FontStyle.NORMAL, true)
                    .useUnicodeLineBreaker(new SpaceBreaker())
                    .withHtmlContent(html, null)
                    .toStream(pdf)
                    .run();
        } catch (IOException e) {
            throw new UncheckedIOException("PDF를 만들지 못했다: " + template, e);
        }
        return pdf.toByteArray();
    }

    // 글꼴에 없는 글자는 라이브러리가 오류 없이 #으로 바꾼다. 틀린 차용증이 남지 않게 만들기 전에 막는다
    // shortcut: 이름에 한자나 é가 있으면 차용증을 만들 수 없다, 그런 회원이 생기면 그 글자가 있는 글꼴을 더한다
    private static void requireDrawable(String html, String template) {
        if (!html.codePoints().allMatch(c -> Character.isWhitespace(c) || GLYPHS.getGlyphId(c) != 0)) {
            throw new IllegalArgumentException("글꼴에 없는 글자가 있어 PDF를 만들지 않는다: " + template);
        }
    }

    private static CmapLookup loadGlyphs() {
        try (InputStream file = font("NanumMyeongjo-Regular.ttf");
             TrueTypeFont font = new TTFParser().parse(new RandomAccessReadBuffer(file))) {
            return font.getUnicodeCmapLookup();
        } catch (IOException e) {
            throw new UncheckedIOException("글꼴을 읽지 못했다", e);
        }
    }

    // 서버에 한글 글꼴이 없어도 되도록 프로그램에 넣어 둔 파일을 쓴다
    private static InputStream font(String fileName) {
        return PdfRenderer.class.getResourceAsStream("/fonts/" + fileName);
    }

    /** 띄어쓰기에서만 줄을 바꾼다. 기본 규칙은 한글을 글자마다 끊어 「주계좌 / 로」처럼 나눈다 */
    private static class SpaceBreaker implements FSTextBreaker {

        private String text;
        private int from;

        @Override
        public void setText(String text) {
            this.text = text;
            this.from = 0;
        }

        @Override
        public int next() {
            int space = text.indexOf(' ', from);
            if (space >= 0) {
                from = space + 1;
            }
            return space;
        }
    }
}
