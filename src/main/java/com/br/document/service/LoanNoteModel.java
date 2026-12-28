package com.br.document.service;

import com.br.document.dto.OriginalDocumentRequest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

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

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy년 M월 d일");
    private static final String DIGITS = "일이삼사오육칠팔구";
    private static final String[] PLACES = {"", "십", "백", "천"};
    private static final String[] GROUPS = {"", "만", "억", "조"};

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
                        .map(i -> new Installment(i.label(), date(i.dueDate()), withComma(i.amount())))
                        .toList(),
                withComma(terms.installments().stream()
                        .mapToLong(OriginalDocumentRequest.Installment::amount)
                        .sum()),
                note.notes(),
                note.contractDateNote());
    }

    private static Party party(OriginalDocumentRequest.Party party) {
        return new Party(party.name(), date(party.birthDate()), party.phone());
    }

    private static String date(LocalDate date) {
        return date.format(DATE);
    }

    static String withComma(long amount) {
        return String.format(Locale.KOREA, "%,d", amount);
    }

    // 앞뒤에 글자를 끼워 금액을 바꾸지 못하게 「일십만」처럼 일을 모두 적고, 만 단위에서 띄어 쓴다
    static String inKorean(long amount) {
        StringBuilder text = new StringBuilder();
        String digits = Long.toString(amount);
        boolean groupHasDigit = false;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(i) - '0';
            int place = digits.length() - 1 - i;
            if (digit > 0) {
                text.append(DIGITS.charAt(digit - 1)).append(PLACES[place % 4]);
                groupHasDigit = true;
            }
            if (place % 4 == 0 && groupHasDigit) {
                text.append(GROUPS[place / 4]).append(' ');
                groupHasDigit = false;
            }
        }
        return text.toString().strip();
    }
}
