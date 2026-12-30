package com.br.document.service;

import java.time.Instant;
import java.util.List;

/**
 * 완납 확인서 한 장의 내용. 이름이 들어 있어 로그에 찍지 않는다.
 *
 * @param lastContractNo 마지막 차용증 번호. 약속 번호와 확인서, 영수증 번호를 여기서 계산한다
 * @param paidOffAt 마지막 입금을 확인한 시각
 * @param installments 실제로 갚은 회차. 나눈 회차는 하나씩 넣고 대체된 회차는 넣지 않는다
 */
record PayoffConfirmation(
        String lastContractNo,
        String lenderName,
        String borrowerName,
        Instant disbursedAt,
        Instant paidOffAt,
        long principal,
        long paidTotal,
        List<Installment> installments,
        Instant issuedAt
) {

    record Installment(String label, Instant paidAt, long amount) {
    }

    // 확인서는 「빌린 돈 전액이 입금되었다」고 적는다. 금액이 어긋나면 틀린 확인서가 남지 않게 만들지 않는다
    PayoffConfirmation {
        long installmentTotal = installments.stream().mapToLong(Installment::amount).sum();
        if (principal != paidTotal || paidTotal != installmentTotal) {
            throw new IllegalArgumentException("빌린 돈과 갚은 돈이 달라 완납 확인서를 만들지 않는다: " + lastContractNo);
        }
    }
}
