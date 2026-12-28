package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamUiState
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

private val USERNAME_REGEX = Regex("^[a-z0-9][a-z0-9._-]{2,63}$")

data class CreateUserFormState(
    val isVisible: Boolean = false,
    val username: String = "",
    val fullName: String = "",
    val specialization: String = "",
    val role: UserRole = UserRole.WORKER,
    val email: String = "",
    val phone: String = "",
    val isSubmitting: Boolean = false,
    val validationError: String? = null,
    val submitError: String? = null
) {
    override fun toString(): String =
        "CreateUserFormState(isVisible=$isVisible, username=***, fullName=***, specialization=$specialization, role=$role, email=***, phone=***, isSubmitting=$isSubmitting, hasValidationError=${validationError != null}, hasSubmitError=${submitError != null})"
}

data class EditUserFormState(
    val isVisible: Boolean = false,
    val userId: String = "",
    val username: String = "",
    val isSelf: Boolean = false,
    val fullName: String = "",
    val specialization: String = "",
    val role: UserRole = UserRole.WORKER,
    val email: String = "",
    val phone: String = "",
    val originalEmail: String? = null,
    val originalPhone: String? = null,
    val isActive: Boolean = true,
    val isSubmitting: Boolean = false,
    val validationError: String? = null,
    val submitError: String? = null
) {
    override fun toString(): String =
        "EditUserFormState(isVisible=$isVisible, userId=$userId, username=***, isSelf=$isSelf, fullName=***, specialization=$specialization, role=$role, email=***, phone=***, isActive=$isActive, isSubmitting=$isSubmitting, hasValidationError=${validationError != null}, hasSubmitError=${submitError != null})"
}

data class TempPasswordDialogData(
    val userId: String,
    val username: String,
    val fullName: String,
    val temporaryPassword: String,
    val title: String
) {
    override fun toString(): String =
        "TempPasswordDialogData(userId=$userId, username=***, fullName=***, temporaryPassword=***, title=$title)"
}

class TeamViewModel(
    private val stateHolder: TeamStateHolder
) : ViewModel() {
    val uiState: StateFlow<TeamUiState> = stateHolder.state

    private val _createFormState = MutableStateFlow(CreateUserFormState())
    val createFormState: StateFlow<CreateUserFormState> = _createFormState.asStateFlow()

    private val _editFormState = MutableStateFlow(EditUserFormState())
    val editFormState: StateFlow<EditUserFormState> = _editFormState.asStateFlow()

    private val _pendingResetUser = MutableStateFlow<UserProfile?>(null)
    val pendingResetUser: StateFlow<UserProfile?> = _pendingResetUser.asStateFlow()

    private val _tempPasswordDialog = MutableStateFlow<TempPasswordDialogData?>(null)
    val tempPasswordDialog: StateFlow<TempPasswordDialogData?> = _tempPasswordDialog.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<UiSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<UiSnackbarEvent> = _snackbarEvents.asSharedFlow()

    private var searchJob: Job? = null

    init {
        stateHolder.syncPermissions()
        if (stateHolder.state.value.permissions.canViewTeam) {
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            stateHolder.refresh()
        }
    }

    fun loadNextPage() {
        viewModelScope.launch {
            val result = stateHolder.loadNextPage()
            if (result is ApiResult.Failure) {
                _snackbarEvents.tryEmit(
                    UiSnackbarEvent(result.error.toPolishMessage(), SnackbarTone.ERROR)
                )
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        stateHolder.updateSearchQuery(query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            stateHolder.refresh()
        }
    }

    fun submitSearch() {
        searchJob?.cancel()
        refresh()
    }

    fun setRoleFilter(role: UserRole?) {
        searchJob?.cancel()
        viewModelScope.launch {
            stateHolder.setRoleFilter(role)
        }
    }

    fun setActiveFilter(isActive: Boolean?) {
        searchJob?.cancel()
        viewModelScope.launch {
            stateHolder.setActiveFilter(isActive)
        }
    }

    // --- Create user flow (ADMIN only) ---

    fun openCreateUserSheet() {
        if (!uiState.value.permissions.canManageTeam) return
        _createFormState.value = CreateUserFormState(isVisible = true)
    }

    fun dismissCreateUserSheet() {
        _createFormState.update {
            if (it.isSubmitting) it else CreateUserFormState()
        }
    }

    fun onCreateUsernameChanged(value: String) {
        _createFormState.update { it.copy(username = value, validationError = null, submitError = null) }
    }

    fun onCreateFullNameChanged(value: String) {
        _createFormState.update { it.copy(fullName = value, validationError = null, submitError = null) }
    }

    fun onCreateSpecializationChanged(value: String) {
        _createFormState.update { it.copy(specialization = value, validationError = null, submitError = null) }
    }

    fun onCreateRoleSelected(role: UserRole) {
        _createFormState.update { it.copy(role = role, validationError = null, submitError = null) }
    }

    fun onCreateEmailChanged(value: String) {
        _createFormState.update { it.copy(email = value, validationError = null, submitError = null) }
    }

    fun onCreatePhoneChanged(value: String) {
        _createFormState.update { it.copy(phone = value, validationError = null, submitError = null) }
    }

    fun submitCreateUser() {
        if (!uiState.value.permissions.canManageTeam) return
        val snapshot = _createFormState.value
        if (snapshot.isSubmitting) return

        val normalizedUsername = snapshot.username.trim().lowercase()
        val fullName = snapshot.fullName.trim()
        val specialization = snapshot.specialization.trim()
        val email = snapshot.email.trim().takeIf { it.isNotEmpty() }
        val phone = snapshot.phone.trim().takeIf { it.isNotEmpty() }

        val validationError = when {
            normalizedUsername.isEmpty() -> "Podaj login użytkownika."
            !USERNAME_REGEX.matches(normalizedUsername) ->
                "Login musi mieć 3–64 znaki, zaczynać się literą lub cyfrą i zawierać tylko małe litery, cyfry, '.', '_' lub '-'."
            fullName.isEmpty() -> "Podaj imię i nazwisko."
            specialization.isEmpty() -> "Podaj specjalizację."
            else -> null
        }

        if (validationError != null) {
            _createFormState.update { it.copy(validationError = validationError) }
            return
        }

        var claimed = false
        _createFormState.update { current ->
            if (current.isSubmitting) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(isSubmitting = true, validationError = null, submitError = null)
            }
        }
        if (!claimed) return

        val request = CreateUserRequest(
            username = normalizedUsername,
            fullName = fullName,
            email = email,
            phone = phone,
            specialization = specialization,
            role = snapshot.role
        )

        viewModelScope.launch {
            when (val result = stateHolder.createUser(request)) {
                is ApiResult.Success -> {
                    val created = result.data
                    _createFormState.value = CreateUserFormState()
                    val tempPassword = created.temporaryPassword
                    if (!tempPassword.isNullOrBlank()) {
                        _tempPasswordDialog.value = TempPasswordDialogData(
                            userId = created.user.id,
                            username = created.user.username,
                            fullName = created.user.fullName,
                            temporaryPassword = tempPassword,
                            title = "Utworzono konto"
                        )
                    } else {
                        _snackbarEvents.tryEmit(
                            UiSnackbarEvent(
                                message = "Dodano pracownika ${created.user.fullName}.",
                                tone = SnackbarTone.SUCCESS
                            )
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _createFormState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = result.error.toPolishMessage()
                        )
                    }
                }
            }
        }
    }

    // --- Edit user flow (ADMIN only) ---

    fun openEditUserSheet(user: UserProfile) {
        if (!uiState.value.permissions.canManageTeam) return
        val isSelf = user.id == uiState.value.currentUserId
        _editFormState.value = EditUserFormState(
            isVisible = true,
            userId = user.id,
            username = user.username,
            isSelf = isSelf,
            fullName = user.fullName,
            specialization = user.specialization,
            role = user.role,
            email = user.email.orEmpty(),
            phone = user.phone.orEmpty(),
            originalEmail = user.email,
            originalPhone = user.phone,
            isActive = user.isActive
        )
    }

    fun dismissEditUserSheet() {
        _editFormState.update {
            if (it.isSubmitting) it else EditUserFormState()
        }
    }

    fun onEditFullNameChanged(value: String) {
        _editFormState.update { it.copy(fullName = value, validationError = null, submitError = null) }
    }

    fun onEditSpecializationChanged(value: String) {
        _editFormState.update { it.copy(specialization = value, validationError = null, submitError = null) }
    }

    fun onEditRoleSelected(role: UserRole) {
        _editFormState.update { current ->
            if (current.isSelf) {
                current
            } else {
                current.copy(role = role, validationError = null, submitError = null)
            }
        }
    }

    fun onEditEmailChanged(value: String) {
        _editFormState.update { it.copy(email = value, validationError = null, submitError = null) }
    }

    fun onEditPhoneChanged(value: String) {
        _editFormState.update { it.copy(phone = value, validationError = null, submitError = null) }
    }

    fun onEditActiveChanged(active: Boolean) {
        _editFormState.update { current ->
            if (current.isSelf) {
                current
            } else {
                current.copy(isActive = active, validationError = null, submitError = null)
            }
        }
    }

    fun submitEditUser() {
        if (!uiState.value.permissions.canManageTeam) return
        val snapshot = _editFormState.value
        if (!snapshot.isVisible || snapshot.isSubmitting) return

        val fullName = snapshot.fullName.trim()
        val specialization = snapshot.specialization.trim()
        val trimmedEmail = snapshot.email.trim()
        val trimmedPhone = snapshot.phone.trim()

        val validationError = when {
            fullName.isEmpty() -> "Podaj imię i nazwisko."
            specialization.isEmpty() -> "Podaj specjalizację."
            else -> null
        }

        if (validationError != null) {
            _editFormState.update { it.copy(validationError = validationError) }
            return
        }

        var claimed = false
        _editFormState.update { current ->
            if (current.isSubmitting) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(isSubmitting = true, validationError = null, submitError = null)
            }
        }
        if (!claimed) return

        val clearEmail = trimmedEmail.isEmpty() && !snapshot.originalEmail.isNullOrBlank()
        val clearPhone = trimmedPhone.isEmpty() && !snapshot.originalPhone.isNullOrBlank()
        val request = UpdateUserRequest(
            fullName = fullName,
            specialization = specialization,
            email = trimmedEmail.takeIf { it.isNotEmpty() },
            clearEmail = clearEmail,
            phone = trimmedPhone.takeIf { it.isNotEmpty() },
            clearPhone = clearPhone,
            role = if (snapshot.isSelf) null else snapshot.role,
            isActive = if (snapshot.isSelf) null else snapshot.isActive
        )

        viewModelScope.launch {
            when (val result = stateHolder.updateUser(snapshot.userId, request)) {
                is ApiResult.Success -> {
                    _editFormState.value = EditUserFormState()
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(
                            message = "Zaktualizowano dane użytkownika ${result.data.fullName}.",
                            tone = SnackbarTone.SUCCESS
                        )
                    )
                }
                is ApiResult.Failure -> {
                    _editFormState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = result.error.toPolishMessage()
                        )
                    }
                }
            }
        }
    }

    fun toggleUserActive(user: UserProfile) {
        if (!uiState.value.permissions.canManageTeam) return
        if (uiState.value.isMutating) return
        if (user.id == uiState.value.currentUserId) {
            _snackbarEvents.tryEmit(
                UiSnackbarEvent("Nie możesz dezaktywować własnego konta.", SnackbarTone.ERROR)
            )
            return
        }
        val nextActive = !user.isActive
        viewModelScope.launch {
            when (val result = stateHolder.updateUser(user.id, UpdateUserRequest(isActive = nextActive))) {
                is ApiResult.Success -> {
                    val label = if (nextActive) "aktywowane" else "dezaktywowane"
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(
                            message = "Konto ${result.data.fullName} zostało $label.",
                            tone = SnackbarTone.SUCCESS
                        )
                    )
                }
                is ApiResult.Failure -> {
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(result.error.toPolishMessage(), SnackbarTone.ERROR)
                    )
                }
            }
        }
    }

    // --- Password reset flow (ADMIN only) ---

    fun requestPasswordReset(user: UserProfile) {
        if (!uiState.value.permissions.canManageTeam) return
        if (!user.isActive) {
            _snackbarEvents.tryEmit(
                UiSnackbarEvent(
                    message = "Najpierw aktywuj konto, aby zresetować hasło.",
                    tone = SnackbarTone.ERROR
                )
            )
            return
        }
        _pendingResetUser.value = user
    }

    fun dismissPasswordResetConfirmation() {
        _pendingResetUser.value = null
    }

    fun confirmPasswordReset() {
        if (!uiState.value.permissions.canManageTeam) return
        if (uiState.value.isMutating) {
            _snackbarEvents.tryEmit(
                UiSnackbarEvent(
                    message = "Inna operacja jest w trakcie. Spróbuj ponownie za chwilę.",
                    tone = SnackbarTone.INFO
                )
            )
            return
        }
        val target = _pendingResetUser.value ?: return
        _pendingResetUser.value = null
        viewModelScope.launch {
            when (val result = stateHolder.resetPassword(target.id)) {
                is ApiResult.Success -> {
                    _tempPasswordDialog.value = TempPasswordDialogData(
                        userId = target.id,
                        username = target.username,
                        fullName = target.fullName,
                        temporaryPassword = result.data.temporaryPassword,
                        title = "Hasło tymczasowe"
                    )
                }
                is ApiResult.Failure -> {
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(result.error.toPolishMessage(), SnackbarTone.ERROR)
                    )
                }
            }
        }
    }

    fun dismissTempPasswordDialog() {
        _tempPasswordDialog.value = null
    }
}
