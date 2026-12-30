package com.br.document.controller;

import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentResponse;
import com.br.document.dto.SignatureImageRequest;
import com.br.document.dto.SignatureImageResponse;
import com.br.document.service.OriginalDocumentService;
import com.br.document.service.SignatureImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 다른 서비스가 부르는 /internal/** 주소. 서비스 토큰은 common의 ServiceTokenInterceptor가 확인한다. */
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
@Tag(name = "document-internal", description = "서비스끼리 부르는 문서 내부 API")
public class DocumentInternalController {

    private final OriginalDocumentService originalDocumentService;
    private final SignatureImageService signatureImageService;

    @Operation(summary = "INT-DOC-01 / F-CTR-17, F-CTR-28 차용증 원문 만들기",
            description = "새로 만들면 201, 같은 제안으로 만든 원문이 있으면 200과 그 지문을 준다. "
                    + "앞 제안의 원문이 있으면 새 제안의 것으로 바꾸고 201")
    @PostMapping("/documents")
    public ResponseEntity<OriginalDocumentResponse> createOriginal(@Valid @RequestBody OriginalDocumentRequest request) {
        OriginalDocumentService.Result result = originalDocumentService.create(request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.document());
    }

    @Operation(summary = "INT-DOC-02 / F-CTR-18 서명 그림 저장",
            description = "PNG를 Base64로 받는다. 1MB, 가로세로 각각 2,000픽셀까지. 열리지 않는 그림은 400")
    @PostMapping("/signature-images")
    @ResponseStatus(HttpStatus.CREATED)
    public SignatureImageResponse saveSignatureImage(@Valid @RequestBody SignatureImageRequest request) {
        return signatureImageService.save(request);
    }
}
