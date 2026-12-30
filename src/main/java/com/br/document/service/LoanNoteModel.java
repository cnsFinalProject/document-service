package com.br.document.service;

import com.br.document.dto.OriginalDocumentRequest;
import java.util.List;

/**
 * 차용증 양식(pdf/loan-note)에 찍을 글자. 숫자와 날짜를 여기서 문자열로 다 바꾸고 양식에서는 바꾸지 않는다.
 */
record LoanNoteModel(
        String contractNo,
        Party lender,
        Party borrower,
        String preamble,
        List<LoanNote.Article> articles,
        List<Installment> installments,
        String installmentTotal,
        List<String> notes,
        String contractDateNote
) {

    record Party(String name, String birthDate, String phone) {
    }

    record Installment(String label, String dueDate, String amount) {
    }

    static LoanNoteModel from(LoanNote note) {
        OriginalDocumentRequest.Terms terms = note.terms();
        return new LoanNoteModel(
                note.contractNo(),
                party(note.parties().lender()),
                party(note.parties().borrower()),
                note.preamble(),
                note.articles(),
                terms.installments().stream()
                        .map(i -> new Installment(
                                i.label(), DocumentText.date(i.dueDate()), DocumentText.withComma(i.amount())))
                        .toList(),
                DocumentText.withComma(terms.installments().stream()
                        .mapToLong(OriginalDocumentRequest.Installment::amount)
                        .sum()),
                note.notes(),
                note.contractDateNote());
    }

    private static Party party(OriginalDocumentRequest.Party party) {
        return new Party(party.name(), DocumentText.date(party.birthDate()), party.phone());
    }
}
