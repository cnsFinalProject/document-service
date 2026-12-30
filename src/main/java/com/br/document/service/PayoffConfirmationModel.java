package com.br.document.service;

import java.util.List;

/**
 * 완납 확인서 양식(pdf/payoff-confirmation)에 찍을 글자. 숫자와 날짜를 여기서 문자열로 다 바꾸고 양식에서는 바꾸지 않는다.
 */
record PayoffConfirmationModel(
        String docNo,
        String targetContract,
        String lenderName,
        String borrowerName,
        String disbursedDate,
        String paidOff,
        String principal,
        String paidTotal,
        List<Installment> installments,
        String installmentTotal,
        String issuedAt,
        String issuedDate
) {

    record Installment(String label, String paidDate, String amount, String receiptDocNo) {
    }

    static PayoffConfirmationModel from(PayoffConfirmation c) {
        String lastContractNo = c.lastContractNo();
        String promiseNo = DocumentNumber.promise(lastContractNo);
        return new PayoffConfirmationModel(
                DocumentNumber.payoffConfirmation(lastContractNo),
                promiseNo.equals(lastContractNo) ? promiseNo : "%s (최종 차용증 %s)".formatted(promiseNo, lastContractNo),
                c.lenderName(),
                c.borrowerName(),
                DocumentText.date(c.disbursedAt()),
                "%s (최종 입금 확인 %s)".formatted(DocumentText.date(c.paidOffAt()), DocumentText.dateTime(c.paidOffAt())),
                won(c.principal()),
                won(c.paidTotal()),
                c.installments().stream()
                        .map(i -> new Installment(i.label(), DocumentText.date(i.paidAt()),
                                DocumentText.withComma(i.amount()), DocumentNumber.receipt(lastContractNo, i.label())))
                        .toList(),
                DocumentText.withComma(c.paidTotal()),
                DocumentText.dateTime(c.issuedAt()),
                DocumentText.date(c.issuedAt()));
    }

    private static String won(long amount) {
        return "금 %s 원정 (₩%s)".formatted(DocumentText.inKorean(amount), DocumentText.withComma(amount));
    }
}
