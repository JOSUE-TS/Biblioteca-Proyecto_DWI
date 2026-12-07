package com.example.biblioteca;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Arranca el contexto completo contra una base de pruebas propia (biblioteca_test), nunca contra la
 * base real: al arrancar se ejecuta MigracionDatos y no debe tocar los datos de "biblioteca".
 * Requiere MySQL/MariaDB local (como el resto del proyecto); la base se crea si no existe.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/biblioteca_test?createDatabaseIfNotExist=true",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class BibliotecaApplicationTests {

	@Test
	void contextLoads() {
	}

}
