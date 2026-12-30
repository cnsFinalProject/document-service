package com.br.document.service;

import com.br.document.entity.TransferKind;
import java.time.Instant;
import java.util.List;

/**
 * 거래 내역 증명서 한 장의 내용. 이름이 들어 있어 로그에 찍지 않는다.
 *
 * @param lastContractNo 마지막 차용증 번호. 약속 번호와 증명서 번호를 여기서 계산한다
 * @param transfers 성공한 송금 모두. 대여 송금 한 건과 갚기를 끝난 순서로 넣는다
 */
record TransactionCertificate(String lastContractNo, List<Transfer> transfers, Instant issuedAt) {

    /** @param installmentLabel 갚은 회차. 대여 송금이면 null */
    record Transfer(
            TransferKind kind,
            String installmentLabel,
            String fromName,
            String toName,
            long amount,
            Instant withdrawnAt,
            Instant depositedAt,
            String withdrawTranId,
            String depositTranId
    ) {
    }

    // 증명서는 다 갚은 약속에만 나간다. 송금 기록이 어긋나면 틀린 증명서가 남지 않게 만들지 않는다
    TransactionCertificate {
        long disbursements = transfers.stream().filter(t -> t.kind() == TransferKind.DISBURSE).count();
        if (disbursements != 1 || total(transfers, TransferKind.DISBURSE) != total(transfers, TransferKind.REPAY)) {
            throw new IllegalArgumentException(
                    "대여 송금이 한 건이 아니거나 변제 합계와 달라 거래 내역 증명서를 만들지 않는다: " + lastContractNo);
        }
    }

    Transfer disbursement() {
        return transfers.stream().filter(t -> t.kind() == TransferKind.DISBURSE).findFirst().orElseThrow();
    }

    long total(TransferKind kind) {
        return total(transfers, kind);
    }

    private static long total(List<Transfer> transfers, TransferKind kind) {
        return transfers.stream().filter(t -> t.kind() == kind).mapToLong(Transfer::amount).sum();
    }
}
