package com.br.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 서명 그림 저장 요청(INT-DOC-02).
 *
 * @param image PNG의 Base64. byte[]로 받으면 형식이 틀렸을 때 그림 일부가 오류 메시지를 거쳐 로그에 남아서 문자열로 받는다
 */
public record SignatureImageRequest(
        @NotNull Long contractId,
        @NotNull @Positive Integer version,
        @NotNull Long userId,
        @NotBlank String image
) {
}
