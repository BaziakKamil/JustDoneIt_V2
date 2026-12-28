package pl.kamilbaziak.justdoneit.domain

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.kamilbaziak.justdoneit.data.NotificationsRepository
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult

data class NotificationsUiState(
    val unreadOnly: Boolean = false,
    val items: List<NotificationItem> = emptyList(),
    val unreadCount: Long = 0L,
    val page: Int = 0,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isMutating: Boolean = false,
    val error: ApiError? = null,
    val actionError: ApiError? = null
) {
    val hasMore: Boolean
        get() = page + 1 < totalPages
}

@OptIn(ExperimentalAtomicApi::class)
class NotificationsStateHolder(
    private val notificationsRepository: NotificationsRepository,
    private val sessionGenerationProvider: () -> Long = { 0L },
    private val onPasswordChangeRequired: (Long) -> Unit = {},
    private val pageSize: Int = NotificationsRepository.DEFAULT_PAGE_SIZE
) {
    private val _state = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = _state.asStateFlow()

    private val loadSequence = AtomicLong(0L)
    private val activeMutations = AtomicInt(0)
    private var appliedUnreadOnly: Boolean? = null

    suspend fun setUnreadOnly(enabled: Boolean): ApiResult<Unit> {
        appliedUnreadOnly = null
        _state.update {
            it.copy(
                unreadOnly = enabled,
                items = emptyList(),
                page = 0,
                totalElements = 0L,
                totalPages = 0,
                isLoadingMore = false,
                error = null
            )
        }
        return refresh()
    }

    suspend fun refresh(): ApiResult<Unit> {
        val sequence = loadSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        val unreadOnly = _state.value.unreadOnly
        _state.update { it.copy(isLoading = true, isLoadingMore = false, error = null) }

        val result = try {
            notificationsRepository.listNotifications(
                unreadOnly = unreadOnly.takeIf { it },
                page = 0,
                size = pageSize
            )
        } catch (e: CancellationException) {
            if (sequence == loadSequence.load()) {
                _state.update { it.copy(isLoading = false) }
            }
            throw e
        }

        if (sequence != loadSequence.load()) {
            return ApiResult.Success(Unit)
        }

        return when (result) {
            is ApiResult.Success -> {
                val data = result.data
                appliedUnreadOnly = unreadOnly
                _state.update {
                    it.copy(
                        items = data.items,
                        unreadCount = data.unreadCount,
                        page = data.page,
                        totalElements = data.totalElements,
                        totalPages = data.totalPages,
                        isLoading = false,
                        error = null
                    )
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isLoading = false, error = result.error) }
                result
            }
        }
    }

    suspend fun loadNextPage(): ApiResult<Unit> {
        val queryUnreadOnly = appliedUnreadOnly ?: return ApiResult.Success(Unit)
        val sequence = loadSequence.load()
        var nextPage = -1
        _state.update { current ->
            if (current.isLoading || current.isLoadingMore || !current.hasMore) {
                nextPage = -1
                current
            } else {
                nextPage = current.page + 1
                current.copy(isLoadingMore = true, actionError = null)
            }
        }
        if (nextPage < 0) {
            return ApiResult.Success(Unit)
        }

        val requestGeneration = sessionGenerationProvider()
        val result = try {
            notificationsRepository.listNotifications(
                unreadOnly = queryUnreadOnly.takeIf { it },
                page = nextPage,
                size = pageSize
            )
        } catch (e: CancellationException) {
            if (sequence == loadSequence.load()) {
                _state.update { it.copy(isLoadingMore = false) }
            }
            throw e
        }

        if (sequence != loadSequence.load()) {
            return ApiResult.Success(Unit)
        }

        return when (result) {
            is ApiResult.Success -> {
                val data = result.data
                _state.update { current ->
                    val existingIds = current.items.mapTo(HashSet()) { it.id }
                    val merged = current.items + data.items.filter { it.id !in existingIds }
                    current.copy(
                        items = merged,
                        unreadCount = data.unreadCount,
                        page = data.page,
                        totalElements = data.totalElements,
                        totalPages = data.totalPages,
                        isLoadingMore = false,
                        actionError = null
                    )
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isLoadingMore = false, actionError = result.error) }
                result
            }
        }
    }

    suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem> {
        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            notificationsRepository.markAsRead(notificationId)
        } catch (e: CancellationException) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw e
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        if (sequence != loadSequence.load()) {
            _state.update { it.copy(isMutating = remaining > 0) }
            return result
        }

        return when (result) {
            is ApiResult.Success -> {
                val updated = result.data
                _state.update { current ->
                    val wasUnread = current.items.firstOrNull { it.id == updated.id }?.isRead == false
                    val nextUnreadCount = if (wasUnread && updated.isRead) {
                        (current.unreadCount - 1L).coerceAtLeast(0L)
                    } else {
                        current.unreadCount
                    }
                    val nextItems = if (current.unreadOnly && updated.isRead) {
                        current.items.filterNot { it.id == updated.id }
                    } else {
                        current.items.map { item -> if (item.id == updated.id) updated else item }
                    }
                    current.copy(
                        items = nextItems,
                        unreadCount = nextUnreadCount,
                        isMutating = remaining > 0
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    suspend fun markAllAsRead(): ApiResult<Unit> {
        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            notificationsRepository.markAllAsRead()
        } catch (e: CancellationException) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw e
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        if (sequence != loadSequence.load()) {
            _state.update { it.copy(isMutating = remaining > 0) }
            return result
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update { current ->
                    val nextItems = if (current.unreadOnly) {
                        emptyList()
                    } else {
                        current.items.map { it.copy(isRead = true) }
                    }
                    current.copy(
                        items = nextItems,
                        unreadCount = 0L,
                        isMutating = remaining > 0
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null, actionError = null) }
    }

    fun reset() {
        loadSequence += 1L
        appliedUnreadOnly = null
        _state.value = NotificationsUiState()
    }
}
