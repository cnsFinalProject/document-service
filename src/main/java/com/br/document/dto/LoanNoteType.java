package com.br.document.dto;

/** API-DOC-01의 type. 문서 종류(DocumentKind) 중 차용증 두 가지만 받는다 */
public enum LoanNoteType {

    /** 서명 전 원문 */
    ORIGINAL,
    /** 두 사람이 서명한 차용증 */
    SIGNED
}
