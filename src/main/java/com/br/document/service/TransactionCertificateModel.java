package com.br.document.service;

import com.br.document.entity.TransferKind;
import java.util.List;

/**
 * 거래 내역 증명서 양식(pdf/transaction-certificate)에 찍을 글자. 숫자와 날짜를 여기서 문자열로 다 바꾸고 양식에서는 바꾸지 않는다.
 */
record TransactionCertificateModel(
        String docNo,
        String targetContract,
        String lenderName,
        String borrowerName,
        List<Transfer> transfers,
        String disbursedTotal,
        String repaidTotal,
        String remaining,
        String issuedDate,
        String issuedAt
) {

    record Transfer(
            String title,
            String fromName,
            String toName,
            String amount,
            String withdrawnAt,
            String depositedAt,
            String withdrawTranId,
            String depositTranId
    ) {
    }

    static TransactionCertificateModel from(TransactionCertificate certificate) {
        String lastContractNo = certificate.lastContractNo();
        String promiseNo = DocumentNumber.promise(lastContractNo);
        TransactionCertificate.Transfer disbursement = certificate.disbursement();
        long disbursed = certificate.total(TransferKind.DISBURSE);
        long repaid = certificate.total(TransferKind.REPAY);
        return new TransactionCertificateModel(
                DocumentNumber.transactionCertificate(lastContractNo),
                promiseNo.equals(lastContractNo) ? promiseNo : "%s (최종 차용증 %s)".formatted(promiseNo, lastContractNo),
                disbursement.fromName(),
                disbursement.toName(),
                certificate.transfers().stream().map(TransactionCertificateModel::transfer).toList(),
                won(disbursed),
                won(repaid),
                won(disbursed - repaid),
                DocumentText.date(certificate.issuedAt()),
                DocumentText.dateTime(certificate.issuedAt()));
    }

    private static Transfer transfer(TransactionCertificate.Transfer transfer) {
        return new Transfer(
                transfer.kind() == TransferKind.DISBURSE ? "대여" : transfer.installmentLabel() + "회차 변제",
                transfer.fromName(),
                transfer.toName(),
                won(transfer.amount()),
                DocumentText.dateTime(transfer.withdrawnAt()),
                DocumentText.dateTime(transfer.depositedAt()),
                transfer.withdrawTranId(),
                transfer.depositTranId());
    }

    private static String won(long amount) {
        return DocumentText.withComma(amount) + "원";
    }
}
