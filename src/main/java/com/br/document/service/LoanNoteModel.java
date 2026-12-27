package com.br.document.service;

import com.br.document.dto.OriginalDocumentRequest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 차용증 양식(pdf/loan-note)에 찍을 글자. 요청 값을 여기서 문자열로 다 바꾸고 양식에서는 바꾸지 않는다.
 *
 * @param amountInKorean 원금의 한글 표기. 「금」과 「원정」은 양식에 있다(예: 삼십만)
 */
record LoanNoteModel(
        String contractNo,
        Party lender,
        Party borrower,
        String amountInKorean,
        String amount,
        List<Installment> installments,
        String installmentTotal
) {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy년 M월 d일");
    private static final String DIGITS = "일이삼사오육칠팔구";
    private static final String[] PLACES = {"", "십", "백", "천"};
    private static final String[] GROUPS = {"", "만", "억", "조"};

    record Party(String name, String birthDate, String phone) {
    }

    record Installment(String label, String dueDate, String amount) {
    }

    static LoanNoteModel from(OriginalDocumentRequest request) {
        OriginalDocumentRequest.Terms terms = request.terms();
        return new LoanNoteModel(
                request.contractNo(),
                party(request.parties().lender()),
                party(request.parties().borrower()),
                inKorean(terms.amount()),
                withComma(terms.amount()),
                terms.installments().stream()
                        .map(i -> new Installment(i.label(), date(i.dueDate()), withComma(i.amount())))
                        .toList(),
                withComma(terms.installments().stream()
                        .mapToLong(OriginalDocumentRequest.Installment::amount)
                        .sum()));
    }

    private static Party party(OriginalDocumentRequest.Party party) {
        return new Party(party.name(), date(party.birthDate()), party.phone());
    }

    private static String date(LocalDate date) {
        return date.format(DATE);
    }

    private static String withComma(long amount) {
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
