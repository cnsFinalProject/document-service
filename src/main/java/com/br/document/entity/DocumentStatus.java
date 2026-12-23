package com.br.document.entity;

/** 문서 상태. 값은 DB tb_ctrt_doc_m.stts_cd의 CHECK 제약과 같다. */
public enum DocumentStatus {

    /** PDF를 만드는 중. 원문은 S3에 넣은 뒤 바로 READY로 저장하므로 이 상태를 거치지 않는다 */
    GENERATING,
    /** 파일이 S3에 있다. S3 위치와 지문은 이 상태일 때만 있다 */
    READY,
    /** 만들지 못함 */
    FAILED
}
