package pl.justdoneit

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTestBase {

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    protected fun resetDatabase() {
        jdbcTemplate.execute(
            """
            TRUNCATE TABLE
                notifications,
                project_comments,
                attachments,
                material_requests,
                stage_assignments,
                stage_tools,
                stages,
                project_status_history,
                projects,
                idempotency_records,
                refresh_tokens,
                users
            CASCADE
            """.trimIndent()
        )
    }

    companion object {
        private val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:17-alpine").apply {
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun registerDatasourceProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }
}
