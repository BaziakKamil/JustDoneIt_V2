package pl.justdoneit.platform

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.Sort
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyErrorCodes
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.InputValidation
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.SqlLikeUtils
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import pl.justdoneit.user.ResetPasswordResponse
import pl.justdoneit.user.TemporaryPasswordGenerator
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserErrorCodes
import pl.justdoneit.user.UserRepository
import pl.justdoneit.user.toProfileResponse
import java.time.Clock
import java.util.UUID

@Service
class PlatformCompanyService(
    private val companyRepository: CompanyRepository,
    private val userRepository: UserRepository,
    private val projectRepository: ProjectRepository,
    private val attachmentRepository: AttachmentRepository,
    private val companySlugNormalizer: CompanySlugNormalizer,
    private val usernameNormalizer: UsernameNormalizer,
    private val emailNormalizer: EmailNormalizer,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val passwordEncoder: PasswordEncoder,
    private val temporaryPasswordGenerator: TemporaryPasswordGenerator,
    private val userSessionInvalidator: UserSessionInvalidator,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun listCompanies(
        isActive: Boolean?,
        search: String?,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<CompanyResponse> {
        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )
        val trimmedSearch = InputValidation.validateSearchQuery(search)
        val hasSearch = trimmedSearch.isNotEmpty()
        val searchPattern = if (hasSearch) SqlLikeUtils.containsPattern(trimmedSearch) else ""

        val companiesPage = companyRepository.searchCompanies(
            isActive = isActive,
            hasSearch = hasSearch,
            searchPattern = searchPattern,
            pageable = pageable
        )

        val companyIds = companiesPage.content.map { it.id }
        if (companyIds.isEmpty()) {
            return companiesPage.map { it.toResponse(EMPTY_STATS) }.toPageResponse()
        }

        val userCountsByCompanyId = userRepository.countUsersByCompanyIds(companyIds).associate { row ->
            (row[0] as UUID) to ((row[1] as Number).toLong() to (row[2] as Number).toLong())
        }
        val projectCountsByCompanyId = projectRepository.countProjectsByCompanyIds(companyIds).associate { row ->
            (row[0] as UUID) to (row[1] as Number).toLong()
        }
        val storageBytesByCompanyId = attachmentRepository.sumFileSizeBytesByCompanyIds(companyIds).associate { row ->
            (row[0] as UUID) to (row[1] as Number).toLong()
        }

        return companiesPage.map { company ->
            val (usersCount, activeUsersCount) = userCountsByCompanyId[company.id] ?: (0L to 0L)
            company.toResponse(
                CompanyStatsResponse(
                    usersCount = usersCount,
                    activeUsersCount = activeUsersCount,
                    projectsCount = projectCountsByCompanyId[company.id] ?: 0L,
                    storageUsedBytes = storageBytesByCompanyId[company.id] ?: 0L
                )
            )
        }.toPageResponse()
    }

    @Transactional(readOnly = true)
    fun getCompany(companyId: UUID): CompanyResponse {
        val company = findCompanyOrThrow(companyId)
        return company.toResponse(loadStats(company.id))
    }

    fun createCompany(request: CreateCompanyRequest): CreateCompanyResponse {
        val validated = validateCreateRequest(request)
        val generatedPassword = if (validated.adminPassword == null) temporaryPasswordGenerator.generate() else null
        val encodedPassword = checkNotNull(
            passwordEncoder.encode(validated.adminPassword ?: checkNotNull(generatedPassword))
        )
        val now = clock.instant()

        val (savedCompany, savedAdmin) = checkNotNull(
            transactionTemplate.execute {
                if (companyRepository.existsBySlug(validated.slug)) {
                    throw slugAlreadyExistsException()
                }
                val company = saveCompanyOrTranslateConflict(
                    CompanyEntity(
                        slug = validated.slug,
                        name = validated.name,
                        isActive = true,
                        maxUsers = validated.maxUsers,
                        maxProjects = validated.maxProjects,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val admin = userRepository.saveAndFlush(
                    UserEntity(
                        companyId = company.id,
                        username = validated.adminUsername,
                        fullName = validated.adminFullName,
                        email = validated.adminEmail,
                        phone = validated.adminPhone,
                        specialization = validated.adminSpecialization,
                        role = UserRole.ADMIN,
                        passwordHash = encodedPassword,
                        mustChangePassword = true,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                company to admin
            }
        )

        val stats = CompanyStatsResponse(
            usersCount = 1L,
            activeUsersCount = 1L,
            projectsCount = 0L,
            storageUsedBytes = 0L
        )
        return CreateCompanyResponse(
            company = savedCompany.toResponse(stats),
            admin = savedAdmin.toProfileResponse(savedCompany),
            temporaryPassword = generatedPassword
        )
    }

    @Transactional
    fun updateCompany(companyId: UUID, request: UpdateCompanyRequest): CompanyResponse {
        val company = findCompanyForUpdateOrThrow(companyId)
        val patch = validateUpdateRequest(request)

        val wasActive = company.isActive
        var changed = false

        if (patch.name != null && patch.name != company.name) {
            company.name = patch.name
            changed = true
        }
        if (patch.clearMaxUsers && company.maxUsers != null) {
            company.maxUsers = null
            changed = true
        } else if (patch.maxUsers != null && patch.maxUsers != company.maxUsers) {
            company.maxUsers = patch.maxUsers
            changed = true
        }
        if (patch.clearMaxProjects && company.maxProjects != null) {
            company.maxProjects = null
            changed = true
        } else if (patch.maxProjects != null && patch.maxProjects != company.maxProjects) {
            company.maxProjects = patch.maxProjects
            changed = true
        }
        if (patch.isActive != null && patch.isActive != company.isActive) {
            company.isActive = patch.isActive
            changed = true
        }

        if (changed) {
            val now = clock.instant()
            company.updatedAt = now
            companyRepository.saveAndFlush(company)
            if (wasActive && !company.isActive) {
                userSessionInvalidator.invalidateCompanySessions(company.id, now)
            } else if (!wasActive && company.isActive) {
                userSessionInvalidator.evictCompanyAuthStateCache(company.id)
            }
        }

        return company.toResponse(loadStats(company.id))
    }

    fun resetCompanyAdminPassword(companyId: UUID, userId: UUID): ResetPasswordResponse {
        val preCheckedAdminId = checkNotNull(
            transactionTemplate.execute {
                findCompanyOrThrow(companyId)
                val targetAdmin = requireCompanyAdmin(companyId, userId)
                if (!targetAdmin.isActive) {
                    throw ConflictException(
                        code = UserErrorCodes.USER_INACTIVE,
                        message = "Cannot reset password for an inactive admin user"
                    )
                }
                targetAdmin.id
            }
        )

        val temporaryPassword = temporaryPasswordGenerator.generate()
        val encodedPassword = checkNotNull(passwordEncoder.encode(temporaryPassword))
        val now = clock.instant()

        transactionTemplate.executeWithoutResult {
            findCompanyForUpdateOrThrow(companyId)
            val managedAdmin = userRepository.findByIdAndCompanyIdForUpdate(preCheckedAdminId, companyId)
                ?: throw ResourceNotFoundException("Admin user not found")
            if (managedAdmin.role != UserRole.ADMIN) {
                throw ResourceNotFoundException("Admin user not found")
            }
            if (!managedAdmin.isActive) {
                throw ConflictException(
                    code = UserErrorCodes.USER_INACTIVE,
                    message = "Cannot reset password for an inactive admin user"
                )
            }
            managedAdmin.passwordHash = encodedPassword
            managedAdmin.mustChangePassword = true
            managedAdmin.tokenVersion += 1L
            managedAdmin.updatedAt = now
            userRepository.save(managedAdmin)
            userSessionInvalidator.invalidateUserSessions(managedAdmin.id, now)
        }

        return ResetPasswordResponse(
            userId = preCheckedAdminId,
            temporaryPassword = temporaryPassword
        )
    }

    private fun requireCompanyAdmin(companyId: UUID, userId: UUID): UserEntity {
        val user = userRepository.findByIdAndCompanyId(userId, companyId)
            ?: throw ResourceNotFoundException("Admin user not found")
        if (user.role != UserRole.ADMIN) {
            throw ResourceNotFoundException("Admin user not found")
        }
        return user
    }

    private fun loadStats(companyId: UUID): CompanyStatsResponse = CompanyStatsResponse(
        usersCount = userRepository.countByCompanyId(companyId),
        activeUsersCount = userRepository.countByCompanyIdAndIsActiveTrue(companyId),
        projectsCount = projectRepository.countByCompanyId(companyId),
        storageUsedBytes = attachmentRepository.sumFileSizeBytesByCompanyId(companyId)
    )

    private fun findCompanyOrThrow(companyId: UUID): CompanyEntity =
        companyRepository.findById(companyId).orElseThrow {
            ResourceNotFoundException("Company not found", CompanyErrorCodes.COMPANY_NOT_FOUND)
        }

    private fun findCompanyForUpdateOrThrow(companyId: UUID): CompanyEntity =
        companyRepository.findByIdForUpdate(companyId)
            ?: throw ResourceNotFoundException("Company not found", CompanyErrorCodes.COMPANY_NOT_FOUND)

    private fun validateCreateRequest(request: CreateCompanyRequest): ValidatedCreateCompany {
        val errors = mutableMapOf<String, String>()
        val slug = companySlugNormalizer.normalizeOrNull(request.slug)
        if (slug == null) {
            errors["slug"] = CompanySlugNormalizer.INVALID_MESSAGE
        } else if (companySlugNormalizer.isReserved(slug)) {
            errors["slug"] = CompanySlugNormalizer.RESERVED_MESSAGE
        }
        val name = InputValidation.validateRequiredText("name", request.name, "Company name", errors)
        if (request.maxUsers != null && request.maxUsers < 1) {
            errors["maxUsers"] = "maxUsers must be at least 1"
        }
        if (request.maxProjects != null && request.maxProjects < 1) {
            errors["maxProjects"] = "maxProjects must be at least 1"
        }

        val admin = request.admin
        val adminUsername = usernameNormalizer.normalizeOrNull(admin.username)
        if (adminUsername == null) {
            errors["admin.username"] = UsernameNormalizer.INVALID_MESSAGE
        }
        val adminFullName = InputValidation.validateRequiredText("admin.fullName", admin.fullName, "Admin full name", errors)
        val adminEmail = admin.email?.takeIf { it.isNotBlank() }?.let { raw ->
            emailNormalizer.normalizeOrNull(raw).also {
                if (it == null) errors["admin.email"] = EmailNormalizer.INVALID_MESSAGE
            }
        }
        val adminPhone = admin.phone?.takeIf { it.isNotBlank() }?.let { raw ->
            phoneNumberNormalizer.normalizeOrNull(raw).also {
                if (it == null) errors["admin.phone"] = PhoneNumberNormalizer.INVALID_MESSAGE
            }
        }
        val adminSpecialization = admin.specialization?.takeIf { it.isNotBlank() }?.let {
            InputValidation.validateRequiredText("admin.specialization", it, "Admin specialization", errors)
        } ?: DEFAULT_ADMIN_SPECIALIZATION
        if (admin.password != null && admin.password.isBlank()) {
            errors["admin.password"] = "Password must not be blank"
        }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        return ValidatedCreateCompany(
            slug = checkNotNull(slug),
            name = checkNotNull(name),
            maxUsers = request.maxUsers,
            maxProjects = request.maxProjects,
            adminUsername = checkNotNull(adminUsername),
            adminFullName = checkNotNull(adminFullName),
            adminEmail = adminEmail,
            adminPhone = adminPhone,
            adminSpecialization = adminSpecialization,
            adminPassword = admin.password
        )
    }

    private fun validateUpdateRequest(request: UpdateCompanyRequest): ValidatedUpdateCompany {
        val errors = mutableMapOf<String, String>()
        val name = request.name?.let { InputValidation.validateRequiredText("name", it, "Company name", errors) }
        if (request.clearMaxUsers && request.maxUsers != null) {
            errors["maxUsers"] = "Cannot set maxUsers and clearMaxUsers simultaneously"
        }
        if (request.maxUsers != null && request.maxUsers < 1) {
            errors["maxUsers"] = "maxUsers must be at least 1"
        }
        if (request.clearMaxProjects && request.maxProjects != null) {
            errors["maxProjects"] = "Cannot set maxProjects and clearMaxProjects simultaneously"
        }
        if (request.maxProjects != null && request.maxProjects < 1) {
            errors["maxProjects"] = "maxProjects must be at least 1"
        }
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        return ValidatedUpdateCompany(
            name = name,
            isActive = request.isActive,
            maxUsers = request.maxUsers,
            clearMaxUsers = request.clearMaxUsers,
            maxProjects = request.maxProjects,
            clearMaxProjects = request.clearMaxProjects
        )
    }

    private fun saveCompanyOrTranslateConflict(company: CompanyEntity): CompanyEntity = try {
        companyRepository.saveAndFlush(company)
    } catch (ex: DataIntegrityViolationException) {
        if (ex.mostSpecificCause.message.orEmpty().contains(UNIQUE_COMPANY_SLUG_CONSTRAINT, ignoreCase = true)) {
            throw slugAlreadyExistsException()
        }
        throw ex
    }

    private fun slugAlreadyExistsException(): ConflictException = ConflictException(
        code = CompanyErrorCodes.COMPANY_SLUG_ALREADY_EXISTS,
        message = "A company with this slug already exists"
    )

    private data class ValidatedCreateCompany(
        val slug: String,
        val name: String,
        val maxUsers: Int?,
        val maxProjects: Int?,
        val adminUsername: String,
        val adminFullName: String,
        val adminEmail: String?,
        val adminPhone: String?,
        val adminSpecialization: String,
        val adminPassword: String?
    )

    private data class ValidatedUpdateCompany(
        val name: String?,
        val isActive: Boolean?,
        val maxUsers: Int?,
        val clearMaxUsers: Boolean,
        val maxProjects: Int?,
        val clearMaxProjects: Boolean
    )

    companion object {
        private const val UNIQUE_COMPANY_SLUG_CONSTRAINT = "uq_companies_slug"
        private const val DEFAULT_ADMIN_SPECIALIZATION = "Administrator"
        private val EMPTY_STATS = CompanyStatsResponse(0L, 0L, 0L, 0L)
        private val DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
        private val ALLOWED_SORT_FIELDS = setOf("createdAt", "updatedAt", "name", "slug", "isActive")
    }
}
