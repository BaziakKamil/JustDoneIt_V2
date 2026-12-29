package pl.justdoneit.dev

import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.mock.env.MockEnvironment
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.attachment.FileStorageService
import pl.justdoneit.comment.ProjectCommentRepository
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.materialrequest.MaterialRequestRepository
import pl.justdoneit.notification.NotificationRepository
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.project.ProjectStatusHistoryRepository
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.UserRepository
import java.time.Clock

class DevDemoDataSeederGuardTest {

    @Test
    fun `rejects prod and production profile variants before touching repositories`() {
        val variants = listOf(
            arrayOf("dev", "prod"),
            arrayOf("dev", "production"),
            arrayOf("dev", "prod-eu"),
            arrayOf("dev", "production_pl")
        )

        for (profiles in variants) {
            val env = MockEnvironment().apply { setActiveProfiles(*profiles) }
            val companyRepo = mock(CompanyRepository::class.java)
            val userRepo = mock(UserRepository::class.java)
            val projectRepo = mock(ProjectRepository::class.java)
            val storage = mock(FileStorageService::class.java)
            val seeder = DevDemoDataSeeder(
                environment = env,
                companyRepository = companyRepo,
                userRepository = userRepo,
                projectRepository = projectRepo,
                projectStatusHistoryRepository = mock(ProjectStatusHistoryRepository::class.java),
                stageRepository = mock(StageRepository::class.java),
                stageAssignmentRepository = mock(StageAssignmentRepository::class.java),
                materialRequestRepository = mock(MaterialRequestRepository::class.java),
                projectCommentRepository = mock(ProjectCommentRepository::class.java),
                attachmentRepository = mock(AttachmentRepository::class.java),
                notificationRepository = mock(NotificationRepository::class.java),
                fileStorageService = storage,
                passwordEncoder = mock(PasswordEncoder::class.java),
                usernameNormalizer = UsernameNormalizer(),
                emailNormalizer = EmailNormalizer(),
                phoneNumberNormalizer = PhoneNumberNormalizer(),
                transactionTemplate = mock(TransactionTemplate::class.java),
                clock = Clock.systemUTC()
            )

            assertThrows(IllegalStateException::class.java) {
                seeder.run(DefaultApplicationArguments())
            }
            verifyNoInteractions(companyRepo, userRepo, projectRepo, storage)
        }
    }
}
