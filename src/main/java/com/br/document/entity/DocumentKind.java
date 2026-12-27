package com.br.document.entity;

/** 문서 종류. 값은 DB tb_ctrt_doc_m.doc_type_cd의 CHECK 제약, API 명세의 DocumentItem.kind와 같다. */
public enum DocumentKind {

    /** 차용증 원문. 합의 때 만들고 두 사람이 이 파일의 지문에 서명한다. 변경 합의로 만든 새 차용증의 원문도 이 값이다 */
    ORIGINAL,
    /** 서명본. 원문에 두 사람의 서명을 얹은 것 */
    SIGNED,
    /** 회차 영수증 */
    RECEIPT,
    /** 완납 확인서 */
    PAYOFF_CONFIRMATION,
    /** 거래 내역 증명서 */
    TRANSACTION_CERTIFICATE
}
