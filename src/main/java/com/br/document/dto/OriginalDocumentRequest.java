package com.br.document.dto;

import com.br.document.entity.DocumentKind;
import java.time.LocalDate;
import java.util.List;

/** 서명 전 차용증(원문) 만들기 요청(INT-DOC-01). 이름과 전화번호가 들어 있어 통째로 로그에 찍지 않는다 */
public record OriginalDocumentRequest(
        Long contractId,
        String contractNo,
        Integer version,
        DocumentKind kind,
        Long offerId,
        Parties parties,
        Terms terms
) {

    public record Parties(Party lender, Party borrower) {
    }

    public record Party(Long userId, String name, LocalDate birthDate, String phone) {
    }

    public record Terms(Long amount, List<Installment> installments) {
    }

    /** @param label 회차 이름. "1"이나 나눈 회차의 "2-1"처럼 온다 */
    public record Installment(String label, LocalDate dueDate, Long amount) {
    }
}
