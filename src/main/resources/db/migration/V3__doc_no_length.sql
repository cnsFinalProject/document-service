-- 바로바로 document_db V3 (2026-12-18) · 문서번호 칸 길이를 표준 도메인에 맞춤
-- 원본 검증 때 올린 사람이 주장한 문서번호도 문서번호(tb_ctrt_doc_m.doc_no, VARCHAR(40))와 같은 길이로 맞춘다.
-- 늘리기만 하므로 기존 값은 그대로 남는다. NULL 여부와 설명은 V2와 같다.
ALTER TABLE tb_doc_cert_l MODIFY COLUMN asrt_doc_no VARCHAR(40) NULL COMMENT '주장문서번호';
