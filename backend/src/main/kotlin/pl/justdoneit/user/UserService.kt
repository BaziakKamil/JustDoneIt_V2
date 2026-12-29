package pl.justdoneit.user

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.Sort
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.company.CompanyErrorCodes
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.shared.AuthenticatedUser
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
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class UserService(
    private val companyRepository: CompanyRepository,
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val usernameNormalizer: UsernameNormalizer,
    private val emailNormalizer: EmailNormalizer,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val temporaryPasswordGenerator: TemporaryPasswordGenerator,
    private val userSessionInvalidator: UserSessionInvalidator,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun getCurrentUser(userId: UUID): UserProfileResponse {
        val user = userRepository.findById(userId).orElseThrow { ResourceNotFoundException("User not found") }
        val company = user.companyId?.let { companyRepository.findById(it).orElse(null) }
        return user.toProfileResponse(company)
    }

    @Transactional(readOnly = true)
    fun listUsers(
        actor: AuthenticatedUser,
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<UserProfileResponse> {
        val companyId = actor.requireCompanyId()
        val company = companyRepository.findById(companyId).orElse(null)
        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val trimmedSearch = InputValidation.validateSearchQuery(search)

        val isAdmin = actor.role == UserRole.ADMIN
        if (!isAdmin && isActive == false) {
            return PageResponse(
                content = emptyList(),
                page = pageable.pageNumber,
                size = pageable.pageSize,
                totalElements = 0L,
                totalPages = 0
            )
        }

        val effectiveActiveFilter = if (isAdmin) isActive else true
        val hasSearch = trimmedSearch.isNotEmpty()
        val searchPattern = if (hasSearch) SqlLikeUtils.containsPattern(trimmedSearch) else ""

        return userRepository.searchUsers(
            companyId = companyId,
            isActive = effectiveActiveFilter,
            role = role,
            hasSearch = hasSearch,
            includeContactSearch = isAdmin,
            searchPattern = searchPattern,
            pageable = pageable
        ).map { if (isAdmin) it.toProfileResponse(company) else it.toSupervisorProfileResponse(company) }.toPageResponse()
    }

    @Transactional(readOnly = true)
    fun getUserById(actor: AuthenticatedUser, userId: UUID): UserProfileResponse {
        val companyId = actor.requireCompanyId()
        val company = companyRepository.findById(companyId).orElse(null)
        val user = findUserInCompanyOrThrow(userId, companyId)
        val isAdmin = actor.role == UserRole.ADMIN
        if (!isAdmin && !user.isActive) {
            throw ResourceNotFoundException("User not found")
        }
        return if (isAdmin) user.toProfileResponse(company) else user.toSupervisorProfileResponse(company)
    }

    fun createUser(actor: AuthenticatedUser, request: CreateUserRequest): CreateUserResponse {
        val companyId = actor.requireCompanyId()
        val errors = mutableMapOf<String, String>()
        val normalizedUsername = validateUsername(request.username, errors)
        val normalizedEmail = parseOptionalEmail(request.email, errors)
        val normalizedPhone = parseOptionalPhone(request.phone, errors)
        val cleanFullName = InputValidation.validateRequiredText("fullName", request.fullName, "Full name", errors)
        val cleanSpecialization = InputValidation.validateRequiredText("specialization", request.specialization, "Specialization", errors)
        if (request.role == UserRole.SUPER_ADMIN) {
            errors["role"] = "SUPER_ADMIN role cannot be assigned within a company"
        }
        val providedPassword = request.password
        if (providedPassword != null && providedPassword.isBlank()) {
            errors["password"] = "Password must not be blank"
        }
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        val generatedPassword = if (providedPassword == null) temporaryPasswordGenerator.generate() else null
        val encodedPassword = checkNotNull(passwordEncoder.encode(providedPassword ?: checkNotNull(generatedPassword)))
        val now = clock.instant()

        val (saved, company) = checkNotNull(
            transactionTemplate.execute {
                val lockedCompany = companyRepository.findByIdForUpdate(companyId)
                    ?: throw ResourceNotFoundException("Company not found", CompanyErrorCodes.COMPANY_NOT_FOUND)
                val maxUsers = lockedCompany.maxUsers
                if (maxUsers != null && userRepository.countByCompanyId(companyId) >= maxUsers) {
                    throw ConflictException(
                        code = CompanyErrorCodes.COMPANY_USER_LIMIT_EXCEEDED,
                        message = "Company user limit ($maxUsers) has been reached"
                    )
                }

                val username = checkNotNull(normalizedUsername)
                if (userRepository.existsByCompanyIdAndUsername(companyId, username)) {
                    throw usernameAlreadyExistsException()
                }
                if (normalizedEmail != null && userRepository.existsByCompanyIdAndEmail(companyId, normalizedEmail)) {
                    throw emailAlreadyExistsException()
                }
                if (normalizedPhone != null && userRepository.existsByCompanyIdAndPhone(companyId, normalizedPhone)) {
                    throw phoneAlreadyExistsException()
                }
                val persisted = saveUserOrTranslateUniqueConflict(
                    UserEntity(
                        companyId = companyId,
                        username = username,
                        fullName = checkNotNull(cleanFullName),
                        email = normalizedEmail,
                        phone = normalizedPhone,
                        specialization = checkNotNull(cleanSpecialization),
                        role = request.role,
                        passwordHash = encodedPassword,
                        mustChangePassword = true,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                persisted to lockedCompany
            }
        )

        return CreateUserResponse(
            user = saved.toProfileResponse(company),
            temporaryPassword = generatedPassword
        )
    }

    @Transactional
    fun updateUser(actor: AuthenticatedUser, userId: UUID, request: UpdateUserRequest): UserProfileResponse {
        val companyId = actor.requireCompanyId()
        val company = companyRepository.findById(companyId).orElse(null)
        val user = findUserInCompanyForUpdateOrThrow(userId, companyId)
        guardSelfModification(actor.userId, user, request)
        val patch = parseAndValidatePatch(request)

        if (patch.username != null && patch.username != user.username &&
            userRepository.existsByCompanyIdAndUsernameAndIdNot(companyId, patch.username, user.id)
        ) {
            throw usernameAlreadyExistsException()
        }
        if (patch.email != null && patch.email != user.email &&
            userRepository.existsByCompanyIdAndEmailAndIdNot(companyId, patch.email, user.id)
        ) {
            throw emailAlreadyExistsException()
        }
        if (patch.phone != null && patch.phone != user.phone &&
            userRepository.existsByCompanyIdAndPhoneAndIdNot(companyId, patch.phone, user.id)
        ) {
            throw phoneAlreadyExistsException()
        }

        val wasActive = user.isActive
        val previousRole = user.role
        val previousEmail = user.email
        val previousPhone = user.phone
        val changed = applyPatch(user, patch)
        if (!changed) {
            return user.toProfileResponse(company)
        }

        val now = clock.instant()
        if ((wasActive && !user.isActive) || previousRole != user.role) {
            user.tokenVersion += 1L
        }
        user.updatedAt = now
        val saved = saveUserOrTranslateUniqueConflict(user)
        val contactsChanged = previousEmail != saved.email || previousPhone != saved.phone
        syncSessionState(saved, wasActive, previousRole, contactsChanged, now)

        return saved.toProfileResponse(company)
    }

    fun resetPassword(actor: AuthenticatedUser, userId: UUID): ResetPasswordResponse {
        val companyId = actor.requireCompanyId()
        val existing = findUserInCompanyOrThrow(userId, companyId)
        if (!existing.isActive) {
            throw ConflictException(
                code = UserErrorCodes.USER_INACTIVE,
                message = "Cannot reset password for an inactive user"
            )
        }

        val temporaryPassword = temporaryPasswordGenerator.generate()
        val encodedPassword = checkNotNull(passwordEncoder.encode(temporaryPassword))
        val now = clock.instant()

        transactionTemplate.executeWithoutResult {
            val managed = findUserInCompanyForUpdateOrThrow(userId, companyId)
            if (!managed.isActive) {
                throw ConflictException(
                    code = UserErrorCodes.USER_INACTIVE,
                    message = "Cannot reset password for an inactive user"
                )
            }
            managed.passwordHash = encodedPassword
            managed.mustChangePassword = true
            managed.tokenVersion += 1L
            managed.updatedAt = now
            userRepository.save(managed)
            userSessionInvalidator.invalidateUserSessions(managed.id, now)
        }

        return ResetPasswordResponse(
            userId = existing.id,
            temporaryPassword = temporaryPassword
        )
    }

    private fun findUserInCompanyOrThrow(userId: UUID, companyId: UUID): UserEntity =
        userRepository.findByIdAndCompanyId(userId, companyId)
            ?: throw ResourceNotFoundException("User not found")

    private fun findUserInCompanyForUpdateOrThrow(userId: UUID, companyId: UUID): UserEntity =
        userRepository.findByIdAndCompanyIdForUpdate(userId, companyId)
            ?: throw ResourceNotFoundException("User not found")

    private fun guardSelfModification(actorId: UUID, target: UserEntity, request: UpdateUserRequest) {
        if (actorId != target.id) return
        if (request.isActive == false) {
            throw ConflictException(
                code = UserErrorCodes.CANNOT_DEACTIVATE_SELF,
                message = "Admin cannot deactivate their own account"
            )
        }
        if (request.role != null && request.role != target.role) {
            throw ConflictException(
                code = UserErrorCodes.CANNOT_CHANGE_OWN_ROLE,
                message = "Admin cannot change their own role"
            )
        }
    }

    private fun validateUsername(raw: String, errors: MutableMap<String, String>): String? {
        val normalized = usernameNormalizer.normalizeOrNull(raw)
        if (normalized == null) {
            errors["username"] = UsernameNormalizer.INVALID_MESSAGE
        }
        return normalized
    }

    private fun validateEmail(raw: String, errors: MutableMap<String, String>): String? {
        val normalized = emailNormalizer.normalizeOrNull(raw)
        if (normalized == null) {
            errors["email"] = EmailNormalizer.INVALID_MESSAGE
        }
        return normalized
    }

    private fun validatePhone(raw: String, errors: MutableMap<String, String>): String? {
        val normalized = phoneNumberNormalizer.normalizeOrNull(raw)
        if (normalized == null) {
            errors["phone"] = PhoneNumberNormalizer.INVALID_MESSAGE
        }
        return normalized
    }

    private fun parseOptionalEmail(raw: String?, errors: MutableMap<String, String>): String? {
        if (raw == null || raw.isBlank()) return null
        return validateEmail(raw, errors)
    }

    private fun parseOptionalPhone(raw: String?, errors: MutableMap<String, String>): String? {
        if (raw == null || raw.isBlank()) return null
        return validatePhone(raw, errors)
    }

    private fun parseAndValidatePatch(request: UpdateUserRequest): ValidatedPatch {
        val errors = mutableMapOf<String, String>()
        val username = request.username?.let { validateUsername(it, errors) }
        val fullName = request.fullName?.let { InputValidation.validateRequiredText("fullName", it, "Full name", errors) }
        val specialization = request.specialization?.let { InputValidation.validateRequiredText("specialization", it, "Specialization", errors) }
        if (request.role == UserRole.SUPER_ADMIN) {
            errors["role"] = "SUPER_ADMIN role cannot be assigned within a company"
        }

        if (request.clearEmail && request.email != null) {
            errors["email"] = "Cannot set email and clearEmail simultaneously"
        }
        val email = if (!request.clearEmail) {
            request.email?.let { validateEmail(it, errors) }
        } else {
            null
        }

        if (request.clearPhone && request.phone != null) {
            errors["phone"] = "Cannot set phone and clearPhone simultaneously"
        }
        val phone = if (!request.clearPhone) {
            request.phone?.let { validatePhone(it, errors) }
        } else {
            null
        }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        return ValidatedPatch(
            username = username,
            fullName = fullName,
            email = email,
            clearEmail = request.clearEmail,
            phone = phone,
            clearPhone = request.clearPhone,
            specialization = specialization,
            role = request.role,
            isActive = request.isActive
        )
    }

    private fun applyPatch(user: UserEntity, patch: ValidatedPatch): Boolean {
        var changed = false
        if (patch.username != null && patch.username != user.username) {
            user.username = patch.username
            changed = true
        }
        if (patch.fullName != null && patch.fullName != user.fullName) {
            user.fullName = patch.fullName
            changed = true
        }
        if (patch.clearEmail && user.email != null) {
            user.email = null
            changed = true
        } else if (patch.email != null && patch.email != user.email) {
            user.email = patch.email
            changed = true
        }
        if (patch.clearPhone && user.phone != null) {
            user.phone = null
            changed = true
        } else if (patch.phone != null && patch.phone != user.phone) {
            user.phone = patch.phone
            changed = true
        }
        if (patch.specialization != null && patch.specialization != user.specialization) {
            user.specialization = patch.specialization
            changed = true
        }
        if (patch.role != null && patch.role != user.role) {
            user.role = patch.role
            changed = true
        }
        if (patch.isActive != null && patch.isActive != user.isActive) {
            user.isActive = patch.isActive
            changed = true
        }
        return changed
    }

    private fun syncSessionState(
        saved: UserEntity,
        wasActive: Boolean,
        previousRole: UserRole,
        contactsChanged: Boolean,
        now: Instant
    ) {
        if ((wasActive && !saved.isActive) || previousRole != saved.role) {
            userSessionInvalidator.invalidateUserSessions(saved.id, now)
        } else {
            if (contactsChanged) {
                userSessionInvalidator.revokePasswordResetTokens(saved.id, now)
            }
            if (wasActive != saved.isActive) {
                userSessionInvalidator.evictAuthStateCache(saved.id)
            }
        }
    }

    private fun saveUserOrTranslateUniqueConflict(user: UserEntity): UserEntity = try {
        userRepository.saveAndFlush(user)
    } catch (ex: DataIntegrityViolationException) {
        val message = ex.mostSpecificCause.message.orEmpty()
        when {
            message.contains(UNIQUE_COMPANY_USERNAME_CONSTRAINT, ignoreCase = true) ||
                message.contains(UNIQUE_PLATFORM_USERNAME_CONSTRAINT, ignoreCase = true) -> throw usernameAlreadyExistsException()
            message.contains(UNIQUE_COMPANY_EMAIL_CONSTRAINT, ignoreCase = true) ||
                message.contains(UNIQUE_PLATFORM_EMAIL_CONSTRAINT, ignoreCase = true) -> throw emailAlreadyExistsException()
            message.contains(UNIQUE_COMPANY_PHONE_CONSTRAINT, ignoreCase = true) ||
                message.contains(UNIQUE_PLATFORM_PHONE_CONSTRAINT, ignoreCase = true) -> throw phoneAlreadyExistsException()
            else -> throw ex
        }
    }

    private fun usernameAlreadyExistsException(): ConflictException = ConflictException(
        code = UserErrorCodes.USERNAME_ALREADY_EXISTS,
        message = "A user with this username already exists"
    )

    private fun emailAlreadyExistsException(): ConflictException = ConflictException(
        code = UserErrorCodes.EMAIL_ALREADY_EXISTS,
        message = "A user with this email address already exists"
    )

    private fun phoneAlreadyExistsException(): ConflictException = ConflictException(
        code = UserErrorCodes.PHONE_ALREADY_EXISTS,
        message = "A user with this phone number already exists"
    )

    private data class ValidatedPatch(
        val username: String?,
        val fullName: String?,
        val email: String?,
        val clearEmail: Boolean,
        val phone: String?,
        val clearPhone: Boolean,
        val specialization: String?,
        val role: UserRole?,
        val isActive: Boolean?
    )

    companion object {
        private const val UNIQUE_COMPANY_USERNAME_CONSTRAINT = "uq_users_company_username"
        private const val UNIQUE_PLATFORM_USERNAME_CONSTRAINT = "uq_users_platform_username"
        private const val UNIQUE_COMPANY_EMAIL_CONSTRAINT = "uq_users_company_email"
        private const val UNIQUE_PLATFORM_EMAIL_CONSTRAINT = "uq_users_platform_email"
        private const val UNIQUE_COMPANY_PHONE_CONSTRAINT = "uq_users_company_phone"
        private const val UNIQUE_PLATFORM_PHONE_CONSTRAINT = "uq_users_platform_phone"
        private val DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
        private val ALLOWED_SORT_FIELDS = setOf("createdAt", "username", "fullName", "role", "isActive")
    }
}
