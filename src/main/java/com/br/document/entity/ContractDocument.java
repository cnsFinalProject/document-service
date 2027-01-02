package com.br.document.entity;

import com.br.common.persistence.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 계약문서기본(tb_ctrt_doc_m). 문서의 위치와 지문이고, 파일은 S3에 있다. 컬럼의 뜻과 CHECK 제약은 V2__init.sql 머리말에 있다.
 * 3.4.2.1(최초 차용증 원문)에 필요한 컬럼만 매핑했다. 근거 변경 요청, 회차, 재시도 컬럼은 그 기능을 만들 때 더한다.
 */
@Entity
@Table(name = "tb_ctrt_doc_m")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContractDocument extends BaseTimeEntity {

    /** API documentId */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sn")
    private Long id;

    /** 문서번호. 차용증이면 contract가 정한 번호(contractNo)를 그대로 쓴다 */
    @Column(name = "doc_no")
    private String docNo;

    @Column(name = "ctrt_sn")
    private Long contractId;

    @Column(name = "crdtr_sn")
    private Long lenderId;

    @Column(name = "dbtr_sn")
    private Long borrowerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type_cd")
    private DocumentKind kind;

    /** 합의한 제안. 종류와 묶어 유일해서 같은 제안의 원문은 하나뿐이다 */
    @Column(name = "bss_prp_sn")
    private Long offerId;

    @Column(name = "bss_chg_sn")
    private Long changeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "stts_cd")
    private DocumentStatus status;

    @Column(name = "s3_key")
    private String s3Key;

    @Column(name = "s3_ver_id")
    private String s3VersionId;

    /** 파일의 SHA-256. 소문자 16진수 64자 */
    @Column(name = "sha256_hash")
    private String sha256;

    /** 문서에 적힌 조건과 글. 이 컬럼(V5)이 생기기 전에 만든 원문이면 null */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "doc_cn")
    private DocumentContent content;

    /** 이날(한국 날짜)부터 지운다. 협상이 끝난 약속의 원문에만 있다 */
    @Column(name = "kpng_end_ymd")
    private LocalDate purgeDate;

    @Builder
    private ContractDocument(String docNo, Long contractId, Long lenderId, Long borrowerId, DocumentKind kind,
                             Long offerId, Long changeId, DocumentStatus status, String s3Key, String s3VersionId, String sha256,
                             DocumentContent content) {
        this.docNo = docNo;
        this.contractId = contractId;
        this.lenderId = lenderId;
        this.borrowerId = borrowerId;
        this.kind = kind;
        this.offerId = offerId;
        this.changeId = changeId;
        this.status = status;
        this.s3Key = s3Key;
        this.s3VersionId = s3VersionId;
        this.sha256 = sha256;
        this.content = content;
    }
}
