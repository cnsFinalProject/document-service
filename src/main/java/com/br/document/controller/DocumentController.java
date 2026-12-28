package com.br.document.controller;

import com.br.common.auth.AuthUser;
import com.br.common.auth.CurrentUser;
import com.br.document.dto.ContractDocumentResponse;
import com.br.document.dto.LoanNoteType;
import com.br.document.service.DocumentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "document", description = "차용증과 문서")
public class DocumentController {

    private final DocumentQueryService documentQueryService;

    @Operation(summary = "API-DOC-01 / F-CTR-17, F-CTR-21, F-CTR-01, F-CTR-20 차용증 조회",
            description = "서명 단계의 원문(type=ORIGINAL)만 준다. version이 없으면 지금 버전")
    @GetMapping("/contracts/{contractId}/document")
    public ContractDocumentResponse getLoanNote(@CurrentUser AuthUser user, @PathVariable Long contractId,
                                                @RequestParam LoanNoteType type,
                                                @RequestParam(required = false) Integer version) {
        return documentQueryService.getLoanNote(contractId, user.userId(), type, version);
    }
}
