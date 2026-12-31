package com.anilkumar.resolveai;

import com.anilkumar.resolveai.tickets.JiraGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@Testcontainers
@SpringBootTest(properties = {
		"spring.flyway.enabled=true",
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

	@Autowired
	JdbcTemplate db;

	@Test
	void contextLoads() {
	}

	@Test
	void productionJiraGatewayIsDisabled() {
		assertFalse(jira.isAvailable());
		assertThrows(IllegalStateException.class, () -> jira.create("{}"));
	}

	@Test
	void databaseRequiresExplicitSettingsAndDoesNotMigrateByDefault() {
		db.execute("CREATE SCHEMA synthetic_knowledge");
		db.execute("CREATE TABLE synthetic_knowledge.knowledge_marker (id integer)");
		var runner = new ApplicationContextRunner()
				.withInitializer(context -> {
					context.getEnvironment().getPropertySources().remove("systemEnvironment");
					context.getEnvironment().getPropertySources().remove("systemProperties");
				})
				.withInitializer(new ConfigDataApplicationContextInitializer())
				.withUserConfiguration(DatabaseConfiguration.class)
				.withConfiguration(AutoConfigurations.of(
						DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class));
		String url = "DATABASE_URL=" + POSTGRES.getJdbcUrl() + "&currentSchema=synthetic_knowledge";
		String username = "DATABASE_USERNAME=" + POSTGRES.getUsername();
		String password = "DATABASE_PASSWORD=" + POSTGRES.getPassword();
		runner.withPropertyValues(username, password)
				.run(context -> assertNotNull(context.getStartupFailure()));
		runner.withPropertyValues(url, password)
				.run(context -> assertNotNull(context.getStartupFailure()));
		runner.withPropertyValues(url, username)
				.run(context -> assertNotNull(context.getStartupFailure()));
		runner.withPropertyValues(url, username, "DATABASE_PASSWORD=")
				.run(context -> assertNotNull(context.getStartupFailure()));
		runner.withPropertyValues(url, username, password).run(context -> {
			assertNull(context.getStartupFailure());
			var jdbc = new JdbcTemplate(context.getBean(javax.sql.DataSource.class));
			assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables "
					+ "WHERE table_schema = 'synthetic_knowledge'", Integer.class));
		});
	}

}
