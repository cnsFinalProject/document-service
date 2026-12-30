package com.br.document.service;

import com.br.document.event.RepaymentRecordedEvent;
import java.time.Instant;

/**
 * 회차 영수증 양식(pdf/receipt)에 찍을 글자. 숫자와 날짜를 여기서 문자열로 다 바꾸고 양식에서는 바꾸지 않는다.
 */
record ReceiptModel(
        String receiptNo,
        String contractNo,
        String lenderName,
        String borrowerName,
        String label,
        String dueDate,
        String paidAt,
        String amount,
        String remainingAfter,
        String withdrawTranId,
        String depositTranId,
        String issuedAt
) {

    static ReceiptModel from(RepaymentRecordedEvent event, String lenderName, String borrowerName, Instant issuedAt) {
        return new ReceiptModel(
                DocumentNumber.receipt(event.contractNo(), event.label()),
                event.contractNo(),
                lenderName,
                borrowerName,
                event.label() + "회차",
                DocumentText.date(event.dueDate()),
                DocumentText.dateTime(event.paidAt()),
                "금 %s 원정 (₩%s)".formatted(
                        DocumentText.inKorean(event.amount()), DocumentText.withComma(event.amount())),
                "%s원 (남은 회차 %d회)".formatted(
                        DocumentText.withComma(event.remainingAfter()), event.remainingInstallments()),
                event.withdrawTranId(),
                event.depositTranId(),
                DocumentText.dateTime(issuedAt));
    }
}
