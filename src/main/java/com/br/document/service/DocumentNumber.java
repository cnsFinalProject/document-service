package com.br.document.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 차용증 번호에서 계산하는 문서번호. 새 차용증은 약속 번호 뒤에 -2, -3이 붙는다 */
final class DocumentNumber {

    private static final Pattern CONTRACT_NO = Pattern.compile("(L-\\d{8}-\\d+)(-\\d+)?");

    private DocumentNumber() {
    }

    /** L-20261119-0042-3 → L-20261119-0042 */
    static String promise(String contractNo) {
        Matcher matcher = CONTRACT_NO.matcher(contractNo);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("차용증 번호 모양이 아니다: " + contractNo);
        }
        return matcher.group(1);
    }

    /** L-20261119-0042-3 → P-20261119-0042 */
    static String payoffConfirmation(String contractNo) {
        return "P" + promise(contractNo).substring(1);
    }

    /** L-20261119-0042-3 → H-20261119-0042 */
    static String transactionCertificate(String contractNo) {
        return "H" + promise(contractNo).substring(1);
    }

    /** L-20261119-0042-3의 5회차 → R-20261119-0042-5 */
    static String receipt(String contractNo, String label) {
        return "R" + promise(contractNo).substring(1) + "-" + label;
    }
}
