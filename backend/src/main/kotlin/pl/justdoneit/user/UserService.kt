package pl.justdoneit.user

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.Sort
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class UserService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val temporaryPasswordGenerator: TemporaryPasswordGenerator,
    private val userSessionInvalidator: UserSessionInvalidator,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun getCurrentUser(userId: UUID): UserProfileResponse =
        findUserOrThrow(userId).toProfileResponse()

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
        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val trimmedSearch = search?.trim().orEmpty()
        if (trimmedSearch.length > MAX_SEARCH_LENGTH) {
            throw ValidationException(mapOf("search" to "Search query must not exceed $MAX_SEARCH_LENGTH characters"))
        }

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
        val searchPattern = if (hasSearch) "%${escapeLikePattern(trimmedSearch.lowercase())}%" else ""

        return userRepository.searchUsers(
            isActive = effectiveActiveFilter,
            role = role,
            hasSearch = hasSearch,
            searchPattern = searchPattern,
            pageable = pageable
        ).map { it.toProfileResponse() }.toPageResponse()
    }

    @Transactional(readOnly = true)
    fun getUserById(actor: AuthenticatedUser, userId: UUID): UserProfileResponse {
        val user = findUserOrThrow(userId)
        if (actor.role != UserRole.ADMIN && !user.isActive) {
            throw ResourceNotFoundException("User not found")
        }
        return user.toProfileResponse()
    }

    fun createUser(request: CreateUserRequest): CreateUserResponse {
        val errors = mutableMapOf<String, String>()
        val normalizedPhone = phoneNumberNormalizer.normalizeOrNull(request.phone)
        if (normalizedPhone == null) {
            errors["phone"] = "Invalid phone number format"
        }
        val cleanFullName = validateTextField("fullName", request.fullName, "Full name", errors)
        val cleanSpecialization = validateTextField("specialization", request.specialization, "Specialization", errors)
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

        val saved = checkNotNull(
            transactionTemplate.execute {
                val phone = checkNotNull(normalizedPhone)
                if (userRepository.existsByPhone(phone)) {
                    throw phoneAlreadyExistsException()
                }
                saveUserOrTranslatePhoneConflict(
                    UserEntity(
                        fullName = checkNotNull(cleanFullName),
                        phone = phone,
                        specialization = checkNotNull(cleanSpecialization),
                        role = request.role,
                        passwordHash = encodedPassword,
                        mustChangePassword = true,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        )

        return CreateUserResponse(
            user = saved.toProfileResponse(),
            temporaryPassword = generatedPassword
        )
    }

    @Transactional
    fun updateUser(actorId: UUID, userId: UUID, request: UpdateUserRequest): UserProfileResponse {
        val user = findUserOrThrow(userId)
        guardSelfModification(actorId, user, request)
        val patch = parseAndValidatePatch(request)

        if (patch.phone != null && patch.phone != user.phone && userRepository.existsByPhoneAndIdNot(patch.phone, user.id)) {
            throw phoneAlreadyExistsException()
        }

        val wasActive = user.isActive
        val previousRole = user.role
        val changed = applyPatch(user, patch)
        if (!changed) {
            return user.toProfileResponse()
        }

        val now = clock.instant()
        user.updatedAt = now
        val saved = saveUserOrTranslatePhoneConflict(user)
        syncSessionState(saved, wasActive, previousRole, now)

        return saved.toProfileResponse()
    }

    fun resetPassword(userId: UUID): ResetPasswordResponse {
        val existing = findUserOrThrow(userId)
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
            val managed = findUserOrThrow(userId)
            if (!managed.isActive) {
                throw ConflictException(
                    code = UserErrorCodes.USER_INACTIVE,
                    message = "Cannot reset password for an inactive user"
                )
            }
            managed.passwordHash = encodedPassword
            managed.mustChangePassword = true
            managed.updatedAt = now
            userRepository.save(managed)
            userSessionInvalidator.invalidateUserSessions(managed.id, now)
        }

        return ResetPasswordResponse(
            userId = existing.id,
            temporaryPassword = temporaryPassword
        )
    }

    private fun findUserOrThrow(userId: UUID): UserEntity =
        userRepository.findById(userId).orElseThrow { ResourceNotFoundException("User not found") }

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

    private fun parseAndValidatePatch(request: UpdateUserRequest): ValidatedPatch {
        val errors = mutableMapOf<String, String>()
        val fullName = request.fullName?.let { validateTextField("fullName", it, "Full name", errors) }
        val specialization = request.specialization?.let { validateTextField("specialization", it, "Specialization", errors) }
        val phone = request.phone?.let { raw ->
            val normalized = phoneNumberNormalizer.normalizeOrNull(raw)
            if (normalized == null) errors["phone"] = "Invalid phone number format"
            normalized
        }
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        return ValidatedPatch(
            fullName = fullName,
            phone = phone,
            specialization = specialization,
            role = request.role,
            isActive = request.isActive
        )
    }

    private fun applyPatch(user: UserEntity, patch: ValidatedPatch): Boolean {
        var changed = false
        if (patch.fullName != null && patch.fullName != user.fullName) {
            user.fullName = patch.fullName
            changed = true
        }
        if (patch.phone != null && patch.phone != user.phone) {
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

    private fun syncSessionState(saved: UserEntity, wasActive: Boolean, previousRole: UserRole, now: Instant) {
        if (wasActive && !saved.isActive) {
            userSessionInvalidator.invalidateUserSessions(saved.id, now)
        } else if (previousRole != saved.role || wasActive != saved.isActive) {
            userSessionInvalidator.evictAuthStateCache(saved.id)
        }
    }

    private fun saveUserOrTranslatePhoneConflict(user: UserEntity): UserEntity = try {
        userRepository.saveAndFlush(user)
    } catch (ex: DataIntegrityViolationException) {
        if (ex.mostSpecificCause.message?.contains(UNIQUE_PHONE_CONSTRAINT, ignoreCase = true) == true) {
            throw phoneAlreadyExistsException()
        }
        throw ex
    }

    private fun validateTextField(
        fieldName: String,
        rawValue: String,
        label: String,
        errors: MutableMap<String, String>
    ): String? {
        if (rawValue.contains('\u0000')) {
            errors[fieldName] = "$label contains invalid characters"
            return null
        }
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            errors[fieldName] = "$label must not be blank"
            return null
        }
        return trimmed
    }

    private fun escapeLikePattern(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    private fun phoneAlreadyExistsException(): ConflictException = ConflictException(
        code = UserErrorCodes.PHONE_ALREADY_EXISTS,
        message = "A user with this phone number already exists"
    )

    private data class ValidatedPatch(
        val fullName: String?,
        val phone: String?,
        val specialization: String?,
        val role: UserRole?,
        val isActive: Boolean?
    )

    companion object {
        private const val MAX_SEARCH_LENGTH = 100
        private const val UNIQUE_PHONE_CONSTRAINT = "uq_users_phone"
        private val DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
        private val ALLOWED_SORT_FIELDS = setOf("createdAt", "fullName", "role", "isActive")
    }
}
