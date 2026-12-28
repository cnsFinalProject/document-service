package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import com.br.document.entity.DocumentKind;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LoanNoteModelTest {

    @Test
    void 요청_값을_차용증에_찍을_글자로_바꾼다() {
        OriginalDocumentRequest request = new OriginalDocumentRequest(
                42L, "L-20261119-0042", 1, DocumentKind.ORIGINAL, 7L,
                new Parties(
                        new Party(11L, "박도윤", LocalDate.of(1998, 4, 12), "010-0000-1111"),
                        new Party(12L, "이하린", LocalDate.of(2001, 9, 3), "010-0000-2222")),
                new Terms(1_100_000L, List.of(
                        new Installment("1", LocalDate.of(2026, 12, 31), 1_000_000L),
                        new Installment("2-1", LocalDate.of(2027, 2, 1), 100_000L))));

        LoanNote note = LoanNote.from(request);

        assertThat(note.articles().getFirst().clauses().getFirst()).contains("금 일백일십만 원정(₩1,100,000)");
        assertThat(LoanNoteModel.from(note)).isEqualTo(new LoanNoteModel(
                "L-20261119-0042",
                new LoanNoteModel.Party("박도윤", "1998년 4월 12일", "010-0000-1111"),
                new LoanNoteModel.Party("이하린", "2001년 9월 3일", "010-0000-2222"),
                note.preamble(),
                note.articles(),
                List.of(
                        new LoanNoteModel.Installment("1", "2026년 12월 31일", "1,000,000"),
                        new LoanNoteModel.Installment("2-1", "2027년 2월 1일", "100,000")),
                "1,100,000",
                note.notes(),
                note.contractDateNote()));
    }

    @ParameterizedTest
    @CsvSource({
            "010-1234-5678, 010-****-5678",
            "01012345678, 010-****-5678",
            "0101234567, 010-***-4567",
            "01012345, ***",
            "+82 10-1234-5678, ***"
    })
    void 전화번호는_가운데를_가린다(String phone, String masked) {
        assertThat(LoanNote.maskPhone(phone)).isEqualTo(masked);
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
        assertThat(LoanNoteModel.inKorean(amount)).isEqualTo(korean);
    }
}
