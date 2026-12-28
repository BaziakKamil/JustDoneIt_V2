package pl.justdoneit.dev

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.core.annotation.Order
import org.springframework.core.env.Environment
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.attachment.AttachmentEntity
import pl.justdoneit.attachment.AttachmentFileValidator
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.attachment.AttachmentType
import pl.justdoneit.attachment.FileStorageService
import pl.justdoneit.comment.ProjectCommentEntity
import pl.justdoneit.comment.ProjectCommentRepository
import pl.justdoneit.materialrequest.MaterialRequestEntity
import pl.justdoneit.materialrequest.MaterialRequestRepository
import pl.justdoneit.materialrequest.MaterialRequestStatus
import pl.justdoneit.notification.NotificationEntity
import pl.justdoneit.notification.NotificationRepository
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.ProjectEntity
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.project.ProjectStatus
import pl.justdoneit.project.ProjectStatusHistoryEntity
import pl.justdoneit.project.ProjectStatusHistoryRepository
import pl.justdoneit.project.stage.AssignmentSource
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.Deflater

@Component
@Profile("dev")
@Order(2)
class DevDemoDataSeeder(
    private val environment: Environment,
    private val userRepository: UserRepository,
    private val projectRepository: ProjectRepository,
    private val projectStatusHistoryRepository: ProjectStatusHistoryRepository,
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository,
    private val materialRequestRepository: MaterialRequestRepository,
    private val projectCommentRepository: ProjectCommentRepository,
    private val attachmentRepository: AttachmentRepository,
    private val notificationRepository: NotificationRepository,
    private val fileStorageService: FileStorageService,
    private val passwordEncoder: PasswordEncoder,
    private val usernameNormalizer: UsernameNormalizer,
    private val emailNormalizer: EmailNormalizer,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(javaClass)

    private data class SeedUsers(
        val admin: UserEntity,
        val supervisor: UserEntity,
        val tNowak: UserEntity,
        val pZielinski: UserEntity,
        val lWojcik: UserEntity
    )

    override fun run(args: ApplicationArguments) {
        val activeProfiles = environment.activeProfiles.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        check(activeProfiles.none(::isProductionProfile)) {
            "DevDemoDataSeeder must never run alongside prod/production profiles (active=$activeProfiles)"
        }

        if (projectRepository.count() > 0L) {
            log.info("Skipping DevDemoDataSeeder: projects table is already populated")
            return
        }

        // Encode BCrypt password once outside the database transaction.
        val encodedDemoPassword = checkNotNull(passwordEncoder.encode(DEMO_PASSWORD)) {
            "PasswordEncoder returned null hash"
        }
        val storedKeys = mutableListOf<String>()

        try {
            val seeded = transactionTemplate.execute {
                if (projectRepository.count() > 0L) {
                    return@execute false
                }
                seedDemoDataset(encodedDemoPassword, storedKeys)
                true
            }

            if (seeded) {
                log.info(
                    "Dev demo data seeded (active logins: k.baziak, m.kowalski, t.nowak, p.zielinski, l.wojcik; inactive: d.mazur; dev password for newly created demo accounts: {})",
                    DEMO_PASSWORD
                )
            }
        } catch (ex: Exception) {
            storedKeys.forEach { key ->
                runCatching { fileStorageService.deleteIfExists(key) }
                    .onFailure { ex.addSuppressed(it) }
            }
            throw ex
        }
    }

    private fun seedDemoDataset(encodedPassword: String, storedKeys: MutableList<String>) {
        val now = clock.instant()
        val today = LocalDate.ofInstant(now, ZoneOffset.UTC)
        val users = seedUsers(encodedPassword, now)

        val p1 = seedInProgressProject(users, now, today, storedKeys)
        seedPlannedPoolProject(users, now, today, storedKeys)
        val p3 = seedDelayedProject(users, now, today, storedKeys)
        seedCompletedProject(users, now, today, storedKeys)
        val p5 = seedClosedProject(users, now, today, storedKeys)

        seedNotifications(users, p1.id, p3.id, p5.id, now)
    }

    private fun seedUsers(encodedPassword: String, now: Instant): SeedUsers {
        val admin = ensureUser(
            username = "k.baziak",
            fullName = "Kamil Baziak",
            email = "kamil@justdoneit.pl",
            phone = "+48601200100",
            specialization = "Właściciel / Nadzór",
            role = UserRole.ADMIN,
            isActive = true,
            encodedPassword = encodedPassword,
            now = now
        )
        val supervisor = ensureUser(
            username = "m.kowalski",
            fullName = "Marek Kowalski",
            email = "marek@justdoneit.pl",
            phone = "+48602340510",
            specialization = "Brygadzista wykończeń",
            role = UserRole.SUPERVISOR,
            isActive = true,
            encodedPassword = encodedPassword,
            now = now
        )
        val tNowak = ensureUser(
            username = "t.nowak",
            fullName = "Tomasz Nowak",
            email = null,
            phone = "+48609412880",
            specialization = "Glazurnik / wykończenia",
            role = UserRole.WORKER,
            isActive = true,
            encodedPassword = encodedPassword,
            now = now
        )
        val pZielinski = ensureUser(
            username = "p.zielinski",
            fullName = "Piotr Zieliński",
            email = "piotr.z@firma.pl",
            phone = "+48511720334",
            specialization = "Elektryk SEP",
            role = UserRole.WORKER,
            isActive = true,
            encodedPassword = encodedPassword,
            now = now
        )
        val lWojcik = ensureUser(
            username = "l.wojcik",
            fullName = "Łukasz Wójcik",
            email = null,
            phone = null,
            specialization = "Hydraulik / biały montaż",
            role = UserRole.WORKER,
            isActive = true,
            encodedPassword = encodedPassword,
            now = now
        )
        ensureUser(
            username = "d.mazur",
            fullName = "Dawid Mazur",
            email = null,
            phone = "+48660112009",
            specialization = "Zabudowy GK / malowanie",
            role = UserRole.WORKER,
            isActive = false,
            encodedPassword = encodedPassword,
            now = now
        )
        return SeedUsers(admin, supervisor, tNowak, pZielinski, lWojcik)
    }

    private fun seedInProgressProject(
        users: SeedUsers,
        now: Instant,
        today: LocalDate,
        storedKeys: MutableList<String>
    ): ProjectEntity {
        val project = projectRepository.save(
            ProjectEntity(
                title = "Remont łazienki głównej i hydroizolacja",
                address = "ul. Mokotowska 42/8, Warszawa",
                description = "Skucie starych płytek, wykonanie hydroizolacji podpłytkowej w strefie mokrej oraz ułożenie gresu wielkoformatowego 120×60.",
                status = ProjectStatus.IN_PROGRESS,
                startDate = today.minusDays(6),
                plannedEndDate = today.plusDays(8),
                supervisorId = users.supervisor.id,
                createdById = users.admin.id,
                createdAt = now.minus(Duration.ofDays(6)),
                updatedAt = now.minus(Duration.ofHours(2))
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Hydroizolacja i okładziny gresowe",
                description = "Przygotowanie podłoża, taśmy narożne, dwie warstwy folii w płynie i montaż gresu.",
                toolsToBring = mutableListOf(
                    "Przecinarka do gresu 120 cm",
                    "Poziomica laserowa 360°",
                    "Mieszadło + 2 wiadra 20L",
                    "Paca zębata 10 mm"
                ),
                status = StageStatus.IN_PROGRESS,
                startedAt = now.minus(Duration.ofDays(5)),
                sortOrder = 1
            )
        )
        stageAssignmentRepository.saveAll(
            listOf(
                StageAssignmentEntity(
                    stageId = stage.id,
                    userId = users.tNowak.id,
                    assignedById = users.supervisor.id,
                    assignmentSource = AssignmentSource.ASSIGNED,
                    startedAt = now.minus(Duration.ofDays(5))
                ),
                StageAssignmentEntity(
                    stageId = stage.id,
                    userId = users.lWojcik.id,
                    assignedById = users.supervisor.id,
                    assignmentSource = AssignmentSource.ASSIGNED,
                    startedAt = now.minus(Duration.ofDays(5))
                )
            )
        )
        saveHistory(project.id, null, ProjectStatus.PLANNED, users.admin.id, null, now.minus(Duration.ofDays(6)))
        saveHistory(project.id, ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS, users.supervisor.id, null, now.minus(Duration.ofDays(5)))

        materialRequestRepository.saveAll(
            listOf(
                MaterialRequestEntity(
                    projectId = project.id,
                    stageId = stage.id,
                    requestedById = users.tNowak.id,
                    targetSupervisorId = users.supervisor.id,
                    itemName = "Klej elastyczny C2TE S1",
                    quantityNote = "6 worków po 25 kg — brakuje na ściany pod prysznicem",
                    status = MaterialRequestStatus.OPEN,
                    createdAt = now.minus(Duration.ofHours(4))
                ),
                MaterialRequestEntity(
                    projectId = project.id,
                    stageId = stage.id,
                    requestedById = users.tNowak.id,
                    targetSupervisorId = users.supervisor.id,
                    itemName = "Fuga epoksydowa jasnoszara",
                    quantityNote = "2 wiadra 5 kg — gotowe do odbioru z magazynu",
                    status = MaterialRequestStatus.PREPARED,
                    createdAt = now.minus(Duration.ofDays(1))
                ),
                MaterialRequestEntity(
                    projectId = project.id,
                    stageId = stage.id,
                    requestedById = users.lWojcik.id,
                    targetSupervisorId = users.supervisor.id,
                    itemName = "Taśma uszczelniająca narożna",
                    quantityNote = "2 rolki po 10 m",
                    status = MaterialRequestStatus.RESOLVED,
                    createdAt = now.minus(Duration.ofDays(3)),
                    resolvedAt = now.minus(Duration.ofDays(2)),
                    resolvedById = users.supervisor.id
                )
            )
        )
        projectCommentRepository.saveAll(
            listOf(
                ProjectCommentEntity(
                    projectId = project.id,
                    authorId = users.tNowak.id,
                    content = "Hydroizolacja w strefie prysznica położona w dwóch warstwach, schnie do jutra rana.",
                    createdAt = now.minus(Duration.ofHours(6))
                ),
                ProjectCommentEntity(
                    projectId = project.id,
                    authorId = users.supervisor.id,
                    content = "Świetnie. Fuga czeka na magazynie przy ul. Puławskiej, klej zamówię z dostawą na jutro 7:30.",
                    createdAt = now.minus(Duration.ofHours(3))
                )
            )
        )
        saveAttachment(
            project.id, stage.id, AttachmentType.PLAN_PDF, "rzut-lazienki-mokotowska.pdf",
            AttachmentFileValidator.MIME_PDF, minimalPdf("Rzut lazienki - Mokotowska 42/8"),
            users.supervisor.id, now.minus(Duration.ofDays(6)), storedKeys
        )
        saveAttachment(
            project.id, stage.id, AttachmentType.STAGE_PHOTO, "hydroizolacja-prysznic.png",
            AttachmentFileValidator.MIME_PNG, minimalPng(0x1F, 0x5C, 0x50),
            users.tNowak.id, now.minus(Duration.ofHours(5)), storedKeys
        )
        return project
    }

    private fun seedPlannedPoolProject(
        users: SeedUsers,
        now: Instant,
        today: LocalDate,
        storedKeys: MutableList<String>
    ): ProjectEntity {
        // Zero StageAssignment rows keeps this project in view=POOL for claim testing.
        val project = projectRepository.save(
            ProjectEntity(
                title = "Zabudowa GK i instalacja elektryczna salonu",
                address = "ul. Klimczaka 14/22, Wilanów",
                description = "Wykonanie ściany medialnej z płyt GK, rozprowadzenie peszli i puszek pod oświetlenie LED oraz gniazda RTV.",
                status = ProjectStatus.PLANNED,
                startDate = today.plusDays(2),
                plannedEndDate = today.plusDays(16),
                supervisorId = users.supervisor.id,
                createdById = users.admin.id,
                createdAt = now.minus(Duration.ofDays(2)),
                updatedAt = now.minus(Duration.ofDays(2))
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Zabudowa GK i okablowanie",
                description = "Wyznaczenie stelaża, ułożenie przewodów i przygotowanie płytowania pod szpachlowanie.",
                toolsToBring = mutableListOf(
                    "Wkrętarka akumulatorowa z magazynkiem",
                    "Bruzdownica + odkurzacz budowlany",
                    "Detektor przewodów pod napięciem"
                ),
                status = StageStatus.PENDING,
                sortOrder = 1
            )
        )
        saveHistory(project.id, null, ProjectStatus.PLANNED, users.admin.id, null, now.minus(Duration.ofDays(2)))
        projectCommentRepository.save(
            ProjectCommentEntity(
                projectId = project.id,
                authorId = users.supervisor.id,
                content = "Projekt czeka w wolnej puli — klucze do odbioru w biurze lub u inwestora od 8:00.",
                createdAt = now.minus(Duration.ofDays(1))
            )
        )
        saveAttachment(
            project.id, stage.id, AttachmentType.PLAN_PDF, "schemat-elektryki-klimczaka.pdf",
            AttachmentFileValidator.MIME_PDF, minimalPdf("Schemat elektryki - Klimczaka 14/22"),
            users.supervisor.id, now.minus(Duration.ofDays(2)), storedKeys
        )
        return project
    }

    private fun seedDelayedProject(
        users: SeedUsers,
        now: Instant,
        today: LocalDate,
        storedKeys: MutableList<String>
    ): ProjectEntity {
        val project = projectRepository.save(
            ProjectEntity(
                title = "Wymiana rozdzielnicy i pionów wod-kan",
                address = "ul. Puławska 118, Mokotów",
                description = "Modernizacja rozdzielnicy głównej 3-fazowej oraz wymiana odcinków pionu wodnego i podejść sanitarnych.",
                status = ProjectStatus.DELAYED,
                startDate = today.minusDays(12),
                plannedEndDate = today.minusDays(1),
                supervisorId = users.supervisor.id,
                createdById = users.admin.id,
                createdAt = now.minus(Duration.ofDays(12)),
                updatedAt = now.minus(Duration.ofHours(10))
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Rozdzielnica główna i piony",
                description = "Demontaż starej tablicy bezpiecznikowej, montaż nowej rozdzielnicy i testy RCD.",
                toolsToBring = mutableListOf(
                    "Miernik instalacji elektrycznych",
                    "Zaciskarka tulejek i końcówek",
                    "Klucze nastawne i obcinak do rur"
                ),
                status = StageStatus.IN_PROGRESS,
                startedAt = now.minus(Duration.ofDays(11)),
                sortOrder = 1
            )
        )
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = stage.id,
                userId = users.pZielinski.id,
                assignedById = users.supervisor.id,
                assignmentSource = AssignmentSource.ASSIGNED,
                startedAt = now.minus(Duration.ofDays(11))
            )
        )
        saveHistory(project.id, null, ProjectStatus.PLANNED, users.admin.id, null, now.minus(Duration.ofDays(12)))
        saveHistory(project.id, ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS, users.pZielinski.id, null, now.minus(Duration.ofDays(11)))
        saveHistory(
            project.id,
            ProjectStatus.IN_PROGRESS,
            ProjectStatus.DELAYED,
            users.supervisor.id,
            "Opóźnienie dostawy rozdzielnicy podtynkowej z hurtowni.",
            now.minus(Duration.ofHours(10))
        )
        materialRequestRepository.save(
            MaterialRequestEntity(
                projectId = project.id,
                stageId = stage.id,
                requestedById = users.pZielinski.id,
                targetSupervisorId = users.supervisor.id,
                itemName = "Wyłącznik różnicowoprądowy 40A typ A",
                quantityNote = "2 szt. — pilne przed odbiorem pomiarów",
                status = MaterialRequestStatus.OPEN,
                createdAt = now.minus(Duration.ofHours(8))
            )
        )
        projectCommentRepository.save(
            ProjectCommentEntity(
                projectId = project.id,
                authorId = users.pZielinski.id,
                content = "Piony wod-kan skończone, czekam na różnicówki 40A i obudowę rozdzielnicy, żeby zamknąć obwody.",
                createdAt = now.minus(Duration.ofHours(7))
            )
        )
        saveAttachment(
            project.id, stage.id, AttachmentType.SITE_PHOTO, "rozdzielnica-stan-zastany.png",
            AttachmentFileValidator.MIME_PNG, minimalPng(0xA6, 0x26, 0x26),
            users.pZielinski.id, now.minus(Duration.ofDays(9)), storedKeys
        )
        return project
    }

    private fun seedCompletedProject(
        users: SeedUsers,
        now: Instant,
        today: LocalDate,
        storedKeys: MutableList<String>
    ): ProjectEntity {
        val project = projectRepository.save(
            ProjectEntity(
                title = "Malowanie i listwy przypodłogowe — biuro 65 m²",
                address = "ul. Sienna 73, Śródmieście",
                description = "Gruntowanie, dwukrotne malowanie ścian farbą lateksową i montaż listew przypodłogowych MDF.",
                status = ProjectStatus.COMPLETED,
                startDate = today.minusDays(10),
                plannedEndDate = today.minusDays(2),
                supervisorId = users.supervisor.id,
                createdById = users.admin.id,
                createdAt = now.minus(Duration.ofDays(10)),
                updatedAt = now.minus(Duration.ofDays(1))
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Malowanie i wykończenie listew",
                description = "Zabezpieczenie podłóg, malowanie na gotowo oraz docinka i akrylowanie listew.",
                toolsToBring = mutableListOf(
                    "Wałki malarskie z kijem teleskopowym",
                    "Ukośnica z tarczą do MDF"
                ),
                status = StageStatus.COMPLETED,
                startedAt = now.minus(Duration.ofDays(9)),
                completedAt = now.minus(Duration.ofDays(1)),
                completionSummary = "Ściany zagruntowane i pomalowane dwukrotnie farbą lateksową, listwy MDF zamontowane i zaakrylowane. Lokal posprzątany do odbioru.",
                sortOrder = 1
            )
        )
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = stage.id,
                userId = users.tNowak.id,
                assignedById = null,
                assignmentSource = AssignmentSource.SELF_CLAIMED,
                startedAt = now.minus(Duration.ofDays(9)),
                finishedAt = null
            )
        )
        saveHistory(project.id, null, ProjectStatus.PLANNED, users.admin.id, null, now.minus(Duration.ofDays(10)))
        saveHistory(project.id, ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS, users.tNowak.id, null, now.minus(Duration.ofDays(9)))
        saveHistory(project.id, ProjectStatus.IN_PROGRESS, ProjectStatus.COMPLETED, users.tNowak.id, null, now.minus(Duration.ofDays(1)))
        saveAttachment(
            project.id, stage.id, AttachmentType.STAGE_PHOTO, "biuro-po-malowaniu.png",
            AttachmentFileValidator.MIME_PNG, minimalPng(0x23, 0x5E, 0x3A),
            users.tNowak.id, now.minus(Duration.ofDays(1)), storedKeys
        )
        return project
    }

    private fun seedClosedProject(
        users: SeedUsers,
        now: Instant,
        today: LocalDate,
        storedKeys: MutableList<String>
    ): ProjectEntity {
        val closureReason = "Odbiór końcowy bez usterek podpisany przez zarządcę wspólnoty."
        val project = projectRepository.save(
            ProjectEntity(
                title = "Klatka schodowa — posadzka żywiczna",
                address = "ul. Dąbrowskiego 7, Stary Mokotów",
                description = "Szlifowanie mechaniczne betonu, gruntowanie epoksydowe i wykonanie antypoślizgowej posadzki żywicznej.",
                status = ProjectStatus.CLOSED,
                closureReason = closureReason,
                startDate = today.minusDays(30),
                plannedEndDate = today.minusDays(15),
                supervisorId = users.admin.id,
                createdById = users.admin.id,
                closedAt = now.minus(Duration.ofDays(14)),
                closedById = users.admin.id,
                createdAt = now.minus(Duration.ofDays(30)),
                updatedAt = now.minus(Duration.ofDays(14))
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Posadzka żywiczna antypoślizgowa",
                description = "Przygotowanie mechaniczne i aplikacja dwóch warstw żywicy epoksydowej.",
                toolsToBring = mutableListOf(
                    "Szlifierka planetarna do betonu",
                    "Rakla zębata i wałek odpowietrzający"
                ),
                status = StageStatus.COMPLETED,
                startedAt = now.minus(Duration.ofDays(29)),
                completedAt = now.minus(Duration.ofDays(16)),
                completionSummary = "Wykonano szlifowanie, gruntowanie epoksydowe i dwie warstwy posadzki żywicznej antypoślizgowej.",
                sortOrder = 1
            )
        )
        // Match ProjectWorkflowService: closing a project keeps finishedAt = null so assigned workers can still view the archive.
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = stage.id,
                userId = users.tNowak.id,
                assignedById = users.admin.id,
                assignmentSource = AssignmentSource.ASSIGNED,
                startedAt = now.minus(Duration.ofDays(29)),
                finishedAt = null
            )
        )
        saveHistory(project.id, null, ProjectStatus.PLANNED, users.admin.id, null, now.minus(Duration.ofDays(30)))
        saveHistory(project.id, ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS, users.tNowak.id, null, now.minus(Duration.ofDays(29)))
        saveHistory(project.id, ProjectStatus.IN_PROGRESS, ProjectStatus.COMPLETED, users.tNowak.id, null, now.minus(Duration.ofDays(16)))
        saveHistory(project.id, ProjectStatus.COMPLETED, ProjectStatus.CLOSED, users.admin.id, closureReason, now.minus(Duration.ofDays(14)))
        projectCommentRepository.save(
            ProjectCommentEntity(
                projectId = project.id,
                authorId = users.admin.id,
                content = "Protokół odbioru zarchiwizowany. Projekt zamknięty bez uwag.",
                createdAt = now.minus(Duration.ofDays(14))
            )
        )
        saveAttachment(
            project.id, stage.id, AttachmentType.PLAN_PDF, "protokol-odbioru-dabrowskiego.pdf",
            AttachmentFileValidator.MIME_PDF, minimalPdf("Protokol odbioru - Dabrowskiego 7"),
            users.admin.id, now.minus(Duration.ofDays(14)), storedKeys
        )
        return project
    }

    private fun seedNotifications(
        users: SeedUsers,
        p1Id: UUID,
        p3Id: UUID,
        p5Id: UUID,
        now: Instant
    ) {
        notificationRepository.saveAll(
            listOf(
                NotificationEntity(
                    recipientUserId = users.supervisor.id,
                    type = NotificationType.MATERIAL_REQUEST_CREATED,
                    title = "Brak materiałowy: Klej elastyczny C2TE S1",
                    body = "Tomasz Nowak zgłosił brak na projekcie „Remont łazienki głównej i hydroizolacja”.",
                    projectId = p1Id,
                    isRead = false,
                    createdAt = now.minus(Duration.ofHours(4))
                ),
                NotificationEntity(
                    recipientUserId = users.supervisor.id,
                    type = NotificationType.MATERIAL_REQUEST_CREATED,
                    title = "Brak materiałowy: Wyłącznik różnicowoprądowy 40A typ A",
                    body = "Piotr Zieliński zgłosił pilny brak na projekcie „Wymiana rozdzielnicy i pionów wod-kan”.",
                    projectId = p3Id,
                    isRead = false,
                    createdAt = now.minus(Duration.ofHours(8))
                ),
                NotificationEntity(
                    recipientUserId = users.tNowak.id,
                    type = NotificationType.MATERIAL_REQUEST_STATUS_CHANGED,
                    title = "Materiał przygotowany: Fuga epoksydowa jasnoszara",
                    body = "Status zgłoszenia na projekcie „Remont łazienki głównej i hydroizolacja” zmieniony na PREPARED.",
                    projectId = p1Id,
                    isRead = false,
                    createdAt = now.minus(Duration.ofHours(12))
                ),
                NotificationEntity(
                    recipientUserId = users.tNowak.id,
                    type = NotificationType.STAGE_ASSIGNED,
                    title = "Przypisano do etapu",
                    body = "Marek Kowalski przypisał Cię do projektu „Remont łazienki głównej i hydroizolacja”.",
                    projectId = p1Id,
                    isRead = false,
                    createdAt = now.minus(Duration.ofDays(5))
                ),
                NotificationEntity(
                    recipientUserId = users.tNowak.id,
                    type = NotificationType.PROJECT_CLOSED,
                    title = "Projekt zamknięty",
                    body = "Projekt „Klatka schodowa — posadzka żywiczna” został definitywnie zamknięty.",
                    projectId = p5Id,
                    isRead = true,
                    readAt = now.minus(Duration.ofDays(13)),
                    createdAt = now.minus(Duration.ofDays(14))
                )
            )
        )
    }

    private fun ensureUser(
        username: String,
        fullName: String,
        email: String?,
        phone: String?,
        specialization: String,
        role: UserRole,
        isActive: Boolean,
        encodedPassword: String,
        now: Instant
    ): UserEntity {
        val normalizedUsername = usernameNormalizer.normalize(username)
        userRepository.findByUsername(normalizedUsername)?.let { return it }

        val normalizedEmail = email?.let { emailNormalizer.normalize(it) }?.let { candidate ->
            if (userRepository.existsByEmail(candidate)) {
                log.warn("Skipping demo email for username={} because it is already used by another account", normalizedUsername)
                null
            } else {
                candidate
            }
        }
        val normalizedPhone = phone?.let { phoneNumberNormalizer.normalize(it) }?.let { candidate ->
            if (userRepository.existsByPhone(candidate)) {
                log.warn("Skipping demo phone for username={} because it is already used by another account", normalizedUsername)
                null
            } else {
                candidate
            }
        }

        return userRepository.save(
            UserEntity(
                username = normalizedUsername,
                fullName = fullName,
                email = normalizedEmail,
                phone = normalizedPhone,
                specialization = specialization,
                role = role,
                passwordHash = encodedPassword,
                mustChangePassword = false,
                isActive = isActive,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    private fun saveHistory(
        projectId: UUID,
        fromStatus: ProjectStatus?,
        toStatus: ProjectStatus,
        changedById: UUID,
        reason: String?,
        createdAt: Instant
    ) {
        projectStatusHistoryRepository.save(
            ProjectStatusHistoryEntity(
                projectId = projectId,
                fromStatus = fromStatus,
                toStatus = toStatus,
                changedById = changedById,
                reason = reason,
                createdAt = createdAt
            )
        )
    }

    private fun saveAttachment(
        projectId: UUID,
        stageId: UUID?,
        type: AttachmentType,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        uploadedById: UUID,
        createdAt: Instant,
        storedKeys: MutableList<String>
    ) {
        val attachmentId = UUID.randomUUID()
        val storageKey = "attachments/$projectId/$attachmentId"
        val storedSize = fileStorageService.store(
            storageKey = storageKey,
            inputStream = ByteArrayInputStream(bytes),
            maxBytes = AttachmentFileValidator.MAX_FILE_SIZE_BYTES
        )
        storedKeys.add(storageKey)
        attachmentRepository.save(
            AttachmentEntity(
                id = attachmentId,
                projectId = projectId,
                stageId = stageId,
                type = type,
                fileName = fileName,
                mimeType = mimeType,
                fileSizeBytes = storedSize,
                storageKey = storageKey,
                uploadedById = uploadedById,
                createdAt = createdAt
            )
        )
    }

    private fun minimalPdf(titleAscii: String): ByteArray {
        val safeText = titleAscii.filter { it in ' '..'~' && it != '(' && it != ')' && it != '\\' }
        val streamContent = "BT /F1 14 Tf 50 750 Td ($safeText) Tj ET"
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
            "4 0 obj\n<< /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream\nendobj\n",
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        )
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        val offsets = mutableListOf(0)
        for (obj in objects) {
            offsets.add(out.size())
            out.write(obj.toByteArray(Charsets.US_ASCII))
        }
        val xrefOffset = out.size()
        out.write("xref\n0 ${objects.size + 1}\n".toByteArray(Charsets.US_ASCII))
        out.write("0000000000 65535 f \n".toByteArray(Charsets.US_ASCII))
        for (i in 1 until offsets.size) {
            out.write(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]).toByteArray(Charsets.US_ASCII))
        }
        out.write(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n"
                .toByteArray(Charsets.US_ASCII)
        )
        return out.toByteArray()
    }

    private fun minimalPng(red: Int, green: Int, blue: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val ihdr = byteArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0, 0, 0)
        writePngChunk(out, "IHDR", ihdr)

        val scanline = byteArrayOf(0, red.toByte(), green.toByte(), blue.toByte())
        val deflater = Deflater()
        deflater.setInput(scanline)
        deflater.finish()
        val idatBuf = ByteArrayOutputStream()
        val tmp = ByteArray(64)
        while (!deflater.finished()) {
            val count = deflater.deflate(tmp)
            idatBuf.write(tmp, 0, count)
        }
        deflater.end()
        writePngChunk(out, "IDAT", idatBuf.toByteArray())
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val length = data.size
        out.write((length ushr 24) and 0xFF)
        out.write((length ushr 16) and 0xFF)
        out.write((length ushr 8) and 0xFF)
        out.write(length and 0xFF)

        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.write(typeBytes)
        out.write(data)

        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        out.write((crc ushr 24) and 0xFF)
        out.write((crc ushr 16) and 0xFF)
        out.write((crc ushr 8) and 0xFF)
        out.write(crc and 0xFF)
    }

    private fun isProductionProfile(profile: String): Boolean =
        profile == "prod" ||
            profile == "production" ||
            profile.startsWith("prod-") ||
            profile.startsWith("prod_") ||
            profile.startsWith("production-") ||
            profile.startsWith("production_")

    companion object {
        const val DEMO_PASSWORD = "JustDoneIt123!"
    }
}
