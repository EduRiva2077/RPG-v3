package com.tebm.v3;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A aplicação inteira pela API. Sem nada configurado, usa um H2 em memória; com TEST_DB_URL, um PostgreSQL vazio com as
 * migrations reais (TEST_DB_DDL=validate e TEST_DB_FLYWAY=true). Lê o almanaque de teste; com TEST_RULES_DIR=../livros, os livros. Todas as classes dividem o banco: cada teste cria a sua campanha.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:tebm;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=",
        "spring.datasource.username=${TEST_DB_USER:sa}",
        "spring.datasource.password=${TEST_DB_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=${TEST_DB_DDL:create-drop}",
        "spring.flyway.enabled=${TEST_DB_FLYWAY:false}",
        "tebm.rules-dir=${TEST_RULES_DIR:src/test/resources/livros-de-teste}",
        "tebm.assets-dir=target/test-assets"
})
public @interface TableTest {
}
