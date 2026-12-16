package com.campus.events.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:migrations;DB_CLOSE_DELAY=-1",
  "spring.datasource.driver-class-name=org.h2.Driver",
  "spring.datasource.username=sa",
  "spring.datasource.password=",
  "spring.jpa.hibernate.ddl-auto=validate",
  "spring.flyway.enabled=true",
  "app.seed.enabled=false",
  "jwt.secret=0123456789abcdef0123456789abcdef"
})
class SchemaMigrationTest {
  @Autowired
  private UserRepository users;

  @Test
  void flywaySchemaMatchesJpaEntities() {
    assertEquals(0, users.count());
  }
}
