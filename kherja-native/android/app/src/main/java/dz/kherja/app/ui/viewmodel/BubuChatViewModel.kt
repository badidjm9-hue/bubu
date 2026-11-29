package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.api.rateLimitRetryAfterSeconds
import dz.kherja.app.data.model.BubuChatAction
import dz.kherja.app.data.model.BubuChatRequest
import dz.kherja.app.data.model.Language
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * One chat row. `text` is null for the local greeting and the canned
 * offline answer — the screen resolves those from string resources so the
 * ViewModel never holds locale-dependent strings (they would go stale if
 * the language changed). `isOfflineCached` marks a reply that came from
 * local strings, never from the server; `isPending` marks a user message
 * the server has not accepted yet.
 */
data class BubuChatItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String? = null,
    val isGreeting: Boolean = false,
    val isOfflineCached: Boolean = false,
    val isPending: Boolean = false,
    val ticketId: String? = null,
    val actions: List<BubuChatAction> = emptyList()
)

/**
 * BUBU AI chat (`POST /bubu/chat`, `GET /bubu/chat/history`) — mirrors iOS
 * BubuChatViewModel.
 *
 * BUBU is the light-blue shy fluffy mascot: short, playful, cheerful,
 * curious and helpful lines, in the app's current language (AR/FR/EN —
 * the app has no separate Darija locale; "ar" is sent and the server may
 * still tag a Darija reply "dz", which is displayed verbatim).
 *
 * Offline honesty (V1 spec, non-negotiable): when there is no
 * connectivity the app NEVER pretends the server replied. The message is
 * kept with `isPending = true` (shown as Pending Synchronization), and a
 * canned local answer is shown clearly marked as an offline / cached
 * answer. Pending messages live in this ViewModel (they are not sent
 * through OfflineSyncService / `/sync/queue`: a chat turn is not a
 * replayable mutation — its reply only exists as the live
 * `POST /bubu/chat` response). When connectivity returns, pending
 * messages are sent in order and the real server reply replaces the
 * canned answer. A manual retry does the same on demand.
 */
class BubuChatViewModel(
    private val api: ApiService,
    private val networkMonitor: NetworkMonitor,
    languageFlow: StateFlow<Language>,
    rideId: String? = null,
    parcelId: String? = null
) : ViewModel() {
    /**
     * The current ride / parcel BUBU may answer about. Updated live by the
     * passenger flow (see PassengerFlow) as the user books or tracks — the
     * constructor defaults are only the initial values.
     */
    @Volatile
    private var currentRideId: String? = rideId

    @Volatile
    private var currentParcelId: String? = parcelId

    fun setContext(rideId: String?, parcelId: String?) {
        currentRideId = rideId
        currentParcelId = parcelId
    }
    private val _messages = MutableStateFlow(
        listOf(BubuChatItem(isUser = false, isGreeting = true))
    )
    val messages: StateFlow<List<BubuChatItem>> = _messages.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()
    fun setInputText(value: String) { _inputText.value = value }

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _isLoadingHistory = MutableStateFlow(false)
    val isLoadingHistory: StateFlow<Boolean> = _isLoadingHistory.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * HTTP 429 state (Phase 5): seconds left before BUBU may be messaged
     * again, from the server's `details.retry_after_seconds`. While
     * non-null, sending is disabled. `_error` holds the sentinel
     * `"bubu_rate_limited"` while rate-limited — the screen resolves it to
     * the localised `bubu_chat_rate_limited` string with the live countdown.
     */
    private val _rateLimitSecondsRemaining = MutableStateFlow<Int?>(null)
    val rateLimitSecondsRemaining: StateFlow<Int?> = _rateLimitSecondsRemaining.asStateFlow()
    private var rateLimitJob: Job? = null

    /** Starts (or restarts) the 429 countdown; sending re-enables at zero. */
    fun startRateLimitCountdown(seconds: Int) {
        rateLimitJob?.cancel()
        _error.value = "bubu_rate_limited"
        _rateLimitSecondsRemaining.value = seconds.coerceAtLeast(1)
        rateLimitJob = viewModelScope.launch {
            var remaining = seconds.coerceAtLeast(1)
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _rateLimitSecondsRemaining.value = remaining.takeIf { it > 0 }
                if (remaining == 0 && _error.value == "bubu_rate_limited") {
                    _error.value = null
                }
            }
        }
    }

    /** Quick-action chips. Tapping one sends its text as the user message. */
    val quickChips: List<Int> = listOf(
        dz.kherja.app.R.string.bubu_chat_chip_book_ride,
        dz.kherja.app.R.string.bubu_chat_chip_negotiate,
        dz.kherja.app.R.string.bubu_chat_chip_track_parcel,
        dz.kherja.app.R.string.bubu_chat_chip_offline,
        dz.kherja.app.R.string.bubu_chat_chip_support
    )

    private var language: Language = Language.ARABIC
    private var historyLoaded = false
    private var wasOnline = true

    val hasPending: Boolean get() = _messages.value.any { it.isPending }

    init {
        viewModelScope.launch {
            languageFlow.collect { language = it }
        }
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                // Retry pending messages as soon as connectivity comes back.
                if (online && !wasOnline) retryPending()
                wasOnline = online
            }
        }
    }

    /** Loads past turns (oldest first) once, when the chat is opened. */
    fun loadHistory() {
        if (historyLoaded || !networkMonitor.isOnline.value) return
        historyLoaded = true
        viewModelScope.launch {
            _isLoadingHistory.value = true
            try {
                val history = api.bubuChatHistory().data
                if (history.isNotEmpty()) {
                    val items = history.map {
                        BubuChatItem(
                            isUser = it.role == "user",
                            text = it.message,
                            ticketId = it.ticketId
                        )
                    }
                    // Keep the local greeting first, then the real history.
                    _messages.update { it + items }
                }
            } catch (e: Exception) {
                // History is a nice-to-have; a failed load must not block chatting.
                _error.value = e.message
            } finally {
                _isLoadingHistory.value = false
            }
        }
    }

    fun sendInput() {
        // Rate-limited: keep the typed text (send() would drop it) so the
        // user can send it once the countdown ends.
        if (_rateLimitSecondsRemaining.value != null) return
        val text = _inputText.value.trim()
        if (text.isEmpty()) return
        _inputText.value = ""
        send(text)
    }

    fun sendChipText(text: String) = send(text)

    fun sendAction(action: BubuChatAction) {
        send(action.label, rideId = action.rideId, parcelId = action.parcelId)
    }

    /** Sends one message; see the class doc for the offline behaviour. */
    fun send(text: String, rideId: String? = null, parcelId: String? = null) {
        if (_isTyping.value || _rateLimitSecondsRemaining.value != null) return
        viewModelScope.launch {
            _error.value = null
            val userItem = BubuChatItem(isUser = true, text = text)
            _messages.update { it + userItem }
            if (!networkMonitor.isOnline.value) {
                markPending(userItem.id)
                appendOfflineAnswer()
                return@launch
            }
            _isTyping.value = true
            try {
                val response = api.bubuChat(
                    BubuChatRequest(
                        message = text,
                        language = language.code,
                        rideId = rideId ?: currentRideId,
                        parcelId = parcelId ?: currentParcelId
                    )
                )
                _messages.update {
                    it + BubuChatItem(
                        isUser = false,
                        text = response.reply,
                        ticketId = response.ticketId,
                        actions = response.actions
                    )
                }
            } catch (e: HttpException) {
                if (e.code() == 429) {
                    // Real HTTP 429 (Phase 4 contract): NOT offline, so the
                    // message is NOT marked Pending — it was refused, not
                    // lost. Sending stays disabled until the countdown ends.
                    startRateLimitCountdown(e.rateLimitRetryAfterSeconds() ?: 60)
                } else {
                    _error.value = e.message
                }
            } catch (e: Exception) {
                if (e is java.io.IOException && !networkMonitor.isOnline.value) {
                    markPending(userItem.id)
                    appendOfflineAnswer()
                } else {
                    _error.value = e.message
                }
            } finally {
                _isTyping.value = false
            }
        }
    }

    /** Sends every pending message in order and appends the real replies. */
    fun retryPending() {
        if (!networkMonitor.isOnline.value || !hasPending || _isTyping.value ||
            _rateLimitSecondsRemaining.value != null
        ) return
        viewModelScope.launch {
            _error.value = null
            _isTyping.value = true
            try {
                val pendingIds = _messages.value.filter { it.isPending }.map { it.id }
                for (id in pendingIds) {
                    val item = _messages.value.firstOrNull { it.id == id } ?: continue
                    val text = item.text ?: continue
                    try {
                        val response = api.bubuChat(
                            BubuChatRequest(
                                message = text,
                                language = language.code,
                                rideId = currentRideId,
                                parcelId = currentParcelId
                            )
                        )
                        _messages.update { list ->
                            val updated = list.map { if (it.id == id) it.copy(isPending = false) else it }
                            val idx = updated.indexOfFirst { it.id == id }
                            val withoutCanned = if (idx >= 0 && idx + 1 < updated.size && updated[idx + 1].isOfflineCached) {
                                updated.filterIndexed { i, _ -> i != idx + 1 }
                            } else updated
                            withoutCanned + BubuChatItem(
                                isUser = false,
                                text = response.reply,
                                ticketId = response.ticketId,
                                actions = response.actions
                            )
                        }
                    } catch (e: HttpException) {
                        // A 429 here also starts the countdown (and stops
                        // the loop: further pending messages would be
                        // refused too).
                        if (e.code() == 429) {
                            startRateLimitCountdown(e.rateLimitRetryAfterSeconds() ?: 60)
                        } else {
                            _error.value = e.message
                        }
                        break
                    } catch (e: Exception) {
                        // Still offline or failed: stays Pending, user can retry.
                        if (e !is java.io.IOException) _error.value = e.message
                        break
                    }
                }
            } finally {
                _isTyping.value = false
            }
        }
    }

    private fun markPending(id: String) {
        _messages.update { list -> list.map { if (it.id == id) it.copy(isPending = true) else it } }
    }

    /** The canned local answer, always labelled as offline/cached. */
    private fun appendOfflineAnswer() {
        _messages.update { it + BubuChatItem(isUser = false, isOfflineCached = true) }
    }
}
