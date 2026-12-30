package com.br.document.event;

import java.time.Instant;
import java.time.LocalDate;

/** EVT-08 갚기 완료(trade → document). 두 사람의 이름은 들어 있지 않다 */
public record RepaymentRecordedEvent(
        Long contractId,
        String contractNo,
        Long installmentId,
        String label,
        LocalDate dueDate,
        Long amount,
        Long remainingAfter,
        Integer remainingInstallments,
        Instant paidAt,
        Long transferId,
        String transferNo,
        String withdrawTranId,
        String depositTranId
) {

    public static final String TOPIC = "repayment-recorded";
}
