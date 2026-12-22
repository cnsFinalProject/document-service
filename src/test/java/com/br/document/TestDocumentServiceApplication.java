package com.br.document;

import org.springframework.boot.SpringApplication;

public class TestDocumentServiceApplication {

	public static void main(String[] args) {
		SpringApplication.from(DocumentServiceApplication::main).with(TestcontainersConfiguration.class, SiloConfiguration.class).run(args);
	}

}
