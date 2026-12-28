package com.br.document.service;

import com.br.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** document 전용 오류 코드. 이름과 HTTP 상태는 API 명세 오류 코드 탭을 따른다 */
public enum DocumentErrorCode implements ErrorCode {

    DOCUMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "문서를 찾을 수 없어요.");

    private final HttpStatus status;
    private final String message;

    DocumentErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
