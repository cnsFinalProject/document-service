package com.br.document.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

/**
 * 문서내용(tb_ctrt_doc_m.doc_cn)에 JSON으로 들어가는 차용증의 조건과 글. PDF에 찍은 것과 같은 값이다.
 * 이미 저장된 행을 계속 읽어야 하므로 필드 이름을 바꾸거나 지우지 않는다. terms와 content의 이름은 앱 응답(API-DOC-01)과 같다.
 * 이름과 생년월일이 들어 있어 로그에 찍지 않는다.
 *
 * @param version 계약 버전
 * @param replacesContractNo 바뀐 차용증이 대체하는 문서번호. 첫 차용증이면 null이고 JSON에도 적지 않는다
 */
public record DocumentContent(
        int version,
        @JsonInclude(JsonInclude.Include.NON_NULL) String replacesContractNo,
        Terms terms,
        Content content
) {

    public record Terms(long amount, List<Installment> installments) {
    }

    // 날짜는 JSON에 "2027-01-31" 글자로 남긴다. 적지 않으면 [2027, 1, 31]로 들어간다
    public record Installment(String label, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate dueDate, long amount) {
    }

    /** @param notes 조항 아래 안내. 번호는 앱이 붙인다 */
    public record Content(
            List<Party> parties,
            String preamble,
            List<Article> articles,
            List<String> notes,
            String contractDateLine
    ) {
    }

    /** @param phoneMasked 가운데를 가린 번호. 전체 번호는 저장하지 않는다 */
    public record Party(
            PartyRole role,
            String name,
            @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate birthDate,
            String phoneMasked,
            boolean identityVerified
    ) {
    }

    /** @param body 항을 줄바꿈으로 이은 글 */
    public record Article(int no, String title, String body) {
    }
}
