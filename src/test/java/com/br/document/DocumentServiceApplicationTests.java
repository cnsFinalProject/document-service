package com.br.document;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import({TestcontainersConfiguration.class, SiloConfiguration.class})
@SpringBootTest
class DocumentServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
