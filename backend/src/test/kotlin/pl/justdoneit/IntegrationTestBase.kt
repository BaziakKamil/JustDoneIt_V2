package pl.justdoneit

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyRepository
import java.nio.file.Files
import java.nio.file.Path

@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTestBase {

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    protected lateinit var companyRepository: CompanyRepository

    protected fun ensureTestCompany(
        slug: String = DEFAULT_COMPANY_SLUG,
        name: String = DEFAULT_COMPANY_NAME,
        isActive: Boolean = true,
        maxUsers: Int? = null,
        maxProjects: Int? = null
    ): CompanyEntity = companyRepository.findBySlug(slug) ?: companyRepository.save(
        CompanyEntity(
            slug = slug,
            name = name,
            isActive = isActive,
            maxUsers = maxUsers,
            maxProjects = maxProjects
        )
    )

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
                password_reset_tokens,
                refresh_tokens,
                users,
                companies
            CASCADE
            """.trimIndent()
        )
    }

    companion object {
        const val DEFAULT_COMPANY_SLUG = "justdoneit"
        const val DEFAULT_COMPANY_NAME = "JustDoneIt"

        private val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:17-alpine").apply {
            start()
        }

        private val testStorageDir: Path = Files.createTempDirectory("justdoneit-test-storage-").also { dir ->
            Runtime.getRuntime().addShutdownHook(Thread {
                dir.toFile().deleteRecursively()
            })
        }

        @JvmStatic
        @DynamicPropertySource
        fun registerDatasourceProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
            registry.add("app.storage.root-path") { testStorageDir.toAbsolutePath().toString() }
        }
    }
}
