package com.anilkumar.resolveai;

import com.anilkumar.resolveai.tickets.JiraGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
@SpringBootTest(properties = {
		"spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.example.test",
		"resolveai.security.audience=synthetic-audience",
		"resolveai.ticket.project-key=SYN",
		"resolveai.ticket.issue-type=Incident",
		"resolveai.ticket.priority-low=Low",
		"resolveai.ticket.priority-medium=Medium",
		"resolveai.ticket.priority-high=High",
		"resolveai.ticket.priority-critical=Highest"
})
class ResolveaiBackendApplicationTests {

	@Container
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
			DockerImageName.parse("postgres:16-alpine"));

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
	}

	@MockitoBean
	JwtDecoder decoder;

	@Autowired
	JiraGateway jira;

	@Test
	void contextLoads() {
	}

	@Test
	void productionJiraGatewayIsDisabled() {
		assertFalse(jira.isAvailable());
		assertThrows(IllegalStateException.class, () -> jira.create("{}"));
	}

}
