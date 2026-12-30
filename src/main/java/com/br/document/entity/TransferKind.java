package com.br.document.entity;

/** 송금 종류. 값은 완납 이벤트(EVT-09)와 앱 응답(API-DOC-03)의 kind와 같다 */
public enum TransferKind {
    DISBURSE,
    REPAY
}
