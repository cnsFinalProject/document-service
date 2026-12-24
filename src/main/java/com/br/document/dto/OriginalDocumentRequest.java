package com.br.document.dto;

import com.br.document.entity.DocumentKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** 서명 전 차용증(원문) 만들기 요청(INT-DOC-01). 이름과 전화번호가 들어 있어 통째로 로그에 찍지 않는다 */
public record OriginalDocumentRequest(
        @NotNull Long contractId,
        @NotBlank @Size(max = 40) String contractNo,
        @NotNull @Positive Integer version,
        @NotNull DocumentKind kind,
        @NotNull Long offerId,
        @NotNull @Valid Parties parties,
        @NotNull @Valid Terms terms
) {

    /** 서명본, 영수증 같은 다른 종류는 이 주소로 만들지 않는다. 비어 있는 경우는 @NotNull이 알린다 */
    @AssertTrue(message = "ORIGINAL만 만들 수 있다")
    public boolean isKindOriginal() {
        return kind == null || kind == DocumentKind.ORIGINAL;
    }

    public record Parties(@NotNull @Valid Party lender, @NotNull @Valid Party borrower) {
    }

    public record Party(
            @NotNull Long userId,
            @NotBlank String name,
            @NotNull LocalDate birthDate,
            @NotBlank String phone
    ) {
    }

    public record Terms(@NotNull @Positive Long amount, @NotEmpty List<@NotNull @Valid Installment> installments) {
    }

    /** @param label 회차 이름. "1"이나 나눈 회차의 "2-1"처럼 온다 */
    public record Installment(@NotBlank String label, @NotNull LocalDate dueDate, @NotNull @Positive Long amount) {
    }
}
