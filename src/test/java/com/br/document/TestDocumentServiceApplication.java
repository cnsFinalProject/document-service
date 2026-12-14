package com.br.document;

import org.springframework.boot.SpringApplication;

/** 로컬에서 MariaDB와 Kafka를 컨테이너로 띄워 앱을 실행한다. Docker가 켜져 있어야 한다. */
public class TestDocumentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.from(DocumentServiceApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
