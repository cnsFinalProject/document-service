-- 바로바로 document_db V5 (2026-12-28) · 문서에 적힌 내용을 담는 칸(doc_cn)을 더한다
-- 개인정보(이름 · 생년월일 · 가린 휴대폰 번호)가 들어가므로 로그에 남기지 않는다. 이미 있는 행은 비워 둔다.
ALTER TABLE tb_ctrt_doc_m
  ADD COLUMN doc_cn JSON NULL COMMENT '문서내용' AFTER kpng_end_ymd;
