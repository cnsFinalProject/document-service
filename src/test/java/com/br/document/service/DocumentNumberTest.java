package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentNumberTest {

    @ParameterizedTest
    @CsvSource({
            "L-20261119-0042, 4, R-20261119-0042-4",
            "L-20261119-0042, 2-1, R-20261119-0042-2-1",
            "L-20261119-0042-2, 2-1, R-20261119-0042-2-1",
            "L-20261119-0042-3, 2-1-1, R-20261119-0042-2-1-1",
            "L-20261119-10000-2, 1, R-20261119-10000-1"
    })
    void 영수증_번호는_새_차용증이어도_약속_번호로_만든다(String contractNo, String label, String receiptNo) {
        assertThat(DocumentNumber.receipt(contractNo, label)).isEqualTo(receiptNo);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "20261119-0042", "R-20261119-0042", "L-20261119", "L-20261119-0042-2-1"})
    void 차용증_번호가_아니면_만들지_않는다(String contractNo) {
        assertThatThrownBy(() -> DocumentNumber.receipt(contractNo, "1")).isInstanceOf(IllegalArgumentException.class);
    }
}
