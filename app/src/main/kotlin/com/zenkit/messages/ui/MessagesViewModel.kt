package com.zenkit.messages.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.messages.data.MessageWriteException
import com.zenkit.messages.data.MessagesRepository
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.search.ConversationSearch
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.receiver.SmsRefreshBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

class MessagesViewModel(
    private val repository: MessagesRepository,
    private val appContext: Context,
) : ViewModel() {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(MessagesUiState())
    val state: StateFlow<MessagesUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MessagesEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MessagesEvent> = _events.asSharedFlow()

    private var loadJob: Job? = null
    private var chatJob: Job? = null
    private var searchJob: Job? = null

    /** 系统短信库最后一次加载出的会话，叠加本地状态后再展示。 */
    private var baseConversations: List<ConversationSummary> = emptyList()

    /** 非默认短信应用发出的短信：按规范化号码分组的本地叠加层（仅本次进程有效）。 */
    private val localSent = LinkedHashMap<String, MutableList<SmsMessage>>()
    private val overlayNames = HashMap<String, String>()
    private var nextLocalId = -1L

    /** 本次会话内已打开过的会话，用于乐观清除未读（非默认应用无法改写系统已读位）。 */
    private val readCleared = HashSet<String>()

    init {
        viewModelScope.launch {
            SmsRefreshBus.events.collect {
                if (_state.value.permission == PermissionUiState.GRANTED) {
                    loadConversations(showLoading = false)
                    val current = _state.value
                    if (current.screen == MessagesScreen.CHAT && current.chat != null) {
                        refreshChat(showLoading = false)
                    }
                }
            }
        }
    }

    /** 每次回到前台调用：同步权限状态并按需刷新列表/会话。 */
    fun onResume() {
        if (MessagesPermissions.hasCore(appContext)) {
            val wasGranted = _state.value.permission == PermissionUiState.GRANTED
            _state.update { it.copy(permission = PermissionUiState.GRANTED) }
            if (loadJob?.isActive != true) {
                loadConversations(showLoading = !wasGranted)
            }
            val current = _state.value
            if (current.screen == MessagesScreen.CHAT && current.chat != null && chatJob?.isActive != true) {
                refreshChat(showLoading = false)
            }
        } else {
            val requested = prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
            _state.update {
                it.copy(permission = if (requested) PermissionUiState.DENIED else PermissionUiState.ONBOARDING)
            }
        }
    }

    fun requestPermission() {
        _events.tryEmit(MessagesEvent.RequestPermission)
    }

    /** 系统权限弹窗返回后调用（必需权限通过即可进入，可选权限被拒不阻塞）。 */
    fun onPermissionResult() {
        prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
        if (MessagesPermissions.hasCore(appContext)) {
            val wasGranted = _state.value.permission == PermissionUiState.GRANTED
            _state.update { it.copy(permission = PermissionUiState.GRANTED) }
            if (!wasGranted) loadConversations(showLoading = true)
        } else {
            _state.update { it.copy(permission = PermissionUiState.DENIED) }
        }
    }

    fun refresh() {
        if (_state.value.permission != PermissionUiState.GRANTED) return
        loadConversations(showLoading = _state.value.conversations.isEmpty())
    }

    // ---------- 搜索 ----------

    fun onQueryChange(query: String) {
        _state.update {
            it.copy(
                query = query,
                filteredConversations = ConversationSearch.filter(it.conversations, query),
            )
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(searchHits = emptyList(), searchingMessages = false) }
            return
        }
        _state.update { it.copy(searchingMessages = true) }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val result = io { repository.searchMessages(query.trim(), SEARCH_LIMIT) }
            result.onSuccess { hits ->
                if (_state.value.query == query) {
                    _state.update { it.copy(searchHits = hits, searchingMessages = false) }
                }
            }.onFailure { e ->
                if (e is SecurityException) {
                    _state.update { it.copy(permission = PermissionUiState.DENIED, searchingMessages = false) }
                } else if (_state.value.query == query) {
                    _state.update { it.copy(searchHits = emptyList(), searchingMessages = false) }
                }
            }
        }
    }

    fun clearQuery() = onQueryChange("")

    // ---------- 会话列表 ----------

    private fun loadConversations(showLoading: Boolean) {
        loadJob?.cancel()
        val show = showLoading || _state.value.conversations.isEmpty()
        _state.update { it.copy(loading = show, error = if (show) null else it.error) }
        loadJob = viewModelScope.launch {
            val result = io { repository.loadConversations() }
            result.onSuccess { list ->
                baseConversations = list
                _state.update { st -> st.copy(loading = false, error = null).withDisplayed() }
            }.onFailure { e ->
                if (e is SecurityException) {
                    _state.update { it.copy(loading = false, permission = PermissionUiState.DENIED) }
                } else {
                    _state.update { st ->
                        st.copy(
                            loading = false,
                            error = if (st.conversations.isEmpty()) "读取短信失败，请稍后重试" else st.error,
                        )
                    }
                }
            }
        }
    }

    private fun MessagesUiState.withDisplayed(): MessagesUiState {
        val overlay = localSent.values.flatten()
        val merged = SentOverlay.mergeConversations(baseConversations, overlay) { key -> overlayNames[key] }
            .map { summary ->
                if (readCleared.contains(SentOverlay.addressKey(summary.address))) {
                    summary.copy(unreadCount = 0)
                } else {
                    summary
                }
            }
        return copy(
            conversations = merged,
            filteredConversations = ConversationSearch.filter(merged, query),
        )
    }

    // ---------- 对话页 ----------

    fun openConversation(conversation: ConversationSummary, focusMessageId: Long? = null) {
        val key = SentOverlay.addressKey(conversation.address)
        readCleared += key
        searchJob?.cancel()
        _state.update {
            it.copy(
                screen = MessagesScreen.CHAT,
                actionSheet = null,
                confirm = null,
                query = "",
                filteredConversations = it.conversations,
                searchHits = emptyList(),
                searchingMessages = false,
                chat = ChatUiState(
                    threadId = conversation.threadId,
                    address = conversation.address,
                    contactName = conversation.contactName,
                    isNew = false,
                    loading = true,
                    focusMessageId = focusMessageId,
                ),
            )
        }
        viewModelScope.launch {
            io { repository.markConversationRead(conversation.threadId, conversation.address) }
        }
        refreshChat(showLoading = true)
    }

    fun openSearchHit(hit: MessageSearchHit) {
        val message = hit.message
        val name = hit.contactName ?: overlayNames[SentOverlay.addressKey(message.address)]
        openConversation(
            ConversationSummary(
                threadId = message.threadId,
                address = message.address,
                contactName = name,
                snippet = ConversationDisplay.snippet(message.body),
                date = message.date,
            ),
            focusMessageId = message.id,
        )
    }

    fun startNewChat() {
        searchJob?.cancel()
        _state.update {
            it.copy(
                screen = MessagesScreen.CHAT,
                actionSheet = null,
                confirm = null,
                query = "",
                filteredConversations = it.conversations,
                searchHits = emptyList(),
                searchingMessages = false,
                chat = ChatUiState(isNew = true, loading = false),
            )
        }
    }

    fun closeChat() {
        val chat = _state.value.chat ?: return
        if (chat.sending) return
        if (chat.hasInput) {
            _state.update {
                it.copy(
                    actionSheet = null,
                    confirm = ConfirmDialogState(
                        action = ConfirmAction.DISCARD_CHAT,
                        title = "放弃未发送的内容？",
                        description = "返回会话列表后，输入框里的内容不会保留。",
                        confirmLabel = "放弃",
                        destructive = true,
                    ),
                )
            }
        } else {
            closeChatNow()
        }
    }

    private fun closeChatNow() {
        chatJob?.cancel()
        _state.update {
            it.copy(
                screen = MessagesScreen.LIST,
                chat = null,
                confirm = null,
                actionSheet = null,
            ).withDisplayed()
        }
        loadConversations(showLoading = false)
    }

    private fun refreshChat(showLoading: Boolean) {
        val chat = _state.value.chat ?: return
        if (chat.isNew) return
        chatJob?.cancel()
        if (showLoading) {
            _state.update { st ->
                st.chat?.let { st.copy(chat = it.copy(loading = true, error = null)) } ?: st
            }
        }
        chatJob = viewModelScope.launch {
            val result = io { repository.loadMessages(chat.threadId, chat.address) }
            result.onSuccess { list ->
                _state.update { st ->
                    val cur = st.chat ?: return@update st
                    if (cur.isNew || SentOverlay.addressKey(cur.address) != SentOverlay.addressKey(chat.address)) {
                        return@update st
                    }
                    val overlay = localSent[SentOverlay.addressKey(cur.address)].orEmpty()
                    st.copy(
                        chat = cur.copy(
                            loading = false,
                            messages = SentOverlay.mergeMessages(list, overlay),
                            error = null,
                        ),
                    )
                }
            }.onFailure { e ->
                if (e is SecurityException) {
                    _state.update { it.copy(permission = PermissionUiState.DENIED) }
                } else {
                    _state.update { st ->
                        val cur = st.chat ?: return@update st
                        if (cur.isNew) return@update st
                        st.copy(chat = cur.copy(loading = false, error = "读取短信失败，请稍后重试"))
                    }
                }
            }
        }
    }

    fun onDraftChange(text: String) {
        _state.update { st ->
            val chat = st.chat ?: return@update st
            if (chat.sending) return@update st
            st.copy(chat = chat.copy(draft = text))
        }
    }

    fun retryChat() {
        refreshChat(showLoading = true)
    }

    fun onRecipientChange(text: String) {
        _state.update { st ->
            val chat = st.chat ?: return@update st
            if (!chat.isNew || chat.sending) return@update st
            st.copy(chat = chat.copy(address = text))
        }
    }

    fun sendMessage() {
        val chat = _state.value.chat ?: return
        if (chat.sending) return
        val recipient = chat.address.trim()
        val body = chat.draft.trim()
        if (chat.isNew) {
            SmsRules.recipientError(recipient)?.let {
                _events.tryEmit(MessagesEvent.Message(it))
                return
            }
        }
        SmsRules.bodyError(body)?.let {
            _events.tryEmit(MessagesEvent.Message(it))
            return
        }
        _state.update { st ->
            st.chat?.let { st.copy(chat = it.copy(sending = true)) } ?: st
        }
        viewModelScope.launch {
            val result = io {
                val outcome = repository.sendSms(recipient, body)
                val name = chat.contactName ?: if (outcome.persisted) repository.resolveContactName(recipient) else null
                outcome to name
            }
            result.onSuccess { (outcome, name) ->
                val key = SentOverlay.addressKey(recipient)
                val threadId = outcome.threadId ?: chat.threadId
                if (outcome.persisted) {
                    _state.update { st ->
                        val cur = st.chat ?: return@update st
                        st.copy(
                            chat = cur.copy(
                                threadId = threadId,
                                address = recipient,
                                contactName = cur.contactName ?: name,
                                isNew = false,
                                draft = "",
                                sending = false,
                            ),
                        )
                    }
                    refreshChat(showLoading = false)
                    loadConversations(showLoading = false)
                } else {
                    val local = SmsMessage(
                        id = nextLocalId--,
                        threadId = threadId,
                        address = recipient,
                        body = body,
                        date = System.currentTimeMillis(),
                        direction = SmsDirection.SENT,
                        read = true,
                    )
                    localSent.getOrPut(key) { ArrayList() } += local
                    if (name != null) overlayNames[key] = name
                    _state.update { st ->
                        val cur = st.chat ?: return@update st
                        st.copy(
                            chat = cur.copy(
                                threadId = threadId,
                                address = recipient,
                                contactName = cur.contactName ?: name,
                                isNew = false,
                                draft = "",
                                sending = false,
                                messages = SentOverlay.mergeMessages(cur.messages, listOf(local)),
                            ),
                        ).withDisplayed()
                    }
                }
                val suffix = if (outcome.parts > 1) "，分 ${outcome.parts} 条发送" else ""
                val text = if (outcome.persisted) {
                    "短信已发送$suffix"
                } else {
                    "短信已发送$suffix（未写入系统短信，设为默认短信应用后可保存记录）"
                }
                _events.tryEmit(MessagesEvent.Message(text))
            }.onFailure { e ->
                _state.update { st ->
                    st.chat?.let { st.copy(chat = it.copy(sending = false)) } ?: st
                }
                _events.tryEmit(MessagesEvent.Message(errorMessage(e, "发送失败，请稍后重试")))
            }
        }
    }

    // ---------- 长按操作 ----------

    fun onConversationLongPress(conversation: ConversationSummary) {
        _state.update { it.copy(actionSheet = LongPressTarget.Conversation(conversation)) }
    }

    fun onMessageLongPress(message: SmsMessage) {
        _state.update { it.copy(actionSheet = LongPressTarget.MessageItem(message)) }
    }

    fun dismissActionSheet() {
        _state.update { it.copy(actionSheet = null) }
    }

    fun copyActionSheetTarget() {
        val target = _state.value.actionSheet ?: return
        val text = when (target) {
            is LongPressTarget.Conversation -> target.conversation.snippet.takeUnless { it == ConversationDisplay.EMPTY_SNIPPET }.orEmpty()
            is LongPressTarget.MessageItem -> target.message.body
        }
        _state.update { it.copy(actionSheet = null) }
        if (text.isBlank()) {
            _events.tryEmit(MessagesEvent.Message("没有可复制的文字内容"))
            return
        }
        val clipboard = appContext.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            _events.tryEmit(MessagesEvent.Message("无法访问剪贴板"))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("短信内容", text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _events.tryEmit(MessagesEvent.Message("已复制到剪贴板"))
        }
    }

    fun requestDeleteActionSheetTarget() {
        val target = _state.value.actionSheet ?: return
        _state.update { st ->
            when (target) {
                is LongPressTarget.Conversation -> {
                    val title = ConversationDisplay.title(target.conversation.address, target.conversation.contactName)
                    st.copy(
                        actionSheet = null,
                        confirm = ConfirmDialogState(
                            action = ConfirmAction.DELETE_CONVERSATION,
                            title = "删除会话？",
                            description = "将删除与「$title」的全部短信，此操作无法撤销。",
                            confirmLabel = "删除",
                            destructive = true,
                            conversation = target.conversation,
                        ),
                    )
                }
                is LongPressTarget.MessageItem -> st.copy(
                    actionSheet = null,
                    confirm = ConfirmDialogState(
                        action = ConfirmAction.DELETE_MESSAGE,
                        title = "删除这条短信？",
                        description = "删除后无法恢复。",
                        confirmLabel = "删除",
                        destructive = true,
                        message = target.message,
                    ),
                )
            }
        }
    }

    fun cancelDialog() {
        _state.update { it.copy(confirm = null) }
    }

    fun confirmDialog() {
        val dialog = _state.value.confirm ?: return
        when (dialog.action) {
            ConfirmAction.DISCARD_CHAT -> {
                _state.update { it.copy(confirm = null) }
                closeChatNow()
            }
            ConfirmAction.DELETE_CONVERSATION -> dialog.conversation?.let(::deleteConversation)
            ConfirmAction.DELETE_MESSAGE -> dialog.message?.let(::deleteMessage)
        }
    }

    private fun deleteConversation(conversation: ConversationSummary) {
        _state.update { it.copy(confirm = null) }
        val key = SentOverlay.addressKey(conversation.address)
        val local = localSent.remove(key)
        overlayNames.remove(key)
        viewModelScope.launch {
            val result = io { repository.deleteConversation(conversation.threadId, conversation.address) }
            result.onSuccess {
                loadConversations(showLoading = false)
                _events.tryEmit(MessagesEvent.Message("已删除会话"))
            }.onFailure { e ->
                if (local != null && e is MessageWriteException && e.message?.startsWith("未找到") == true) {
                    // 该会话只存在于本地叠加层，没有系统短信可删，直接清理本地即可。
                    _state.update { it.withDisplayed() }
                    _events.tryEmit(MessagesEvent.Message("已删除会话"))
                } else {
                    if (local != null) localSent[key] = local
                    _state.update { it.withDisplayed() }
                    _events.tryEmit(MessagesEvent.Message(errorMessage(e, "删除失败，请稍后重试")))
                }
            }
        }
    }

    private fun deleteMessage(message: SmsMessage) {
        _state.update { it.copy(confirm = null) }
        val key = SentOverlay.addressKey(message.address)
        if (message.id < 0) {
            localSent[key]?.removeAll { it.id == message.id }
            if (localSent[key]?.isEmpty() == true) localSent.remove(key)
            _state.update { st ->
                val chat = st.chat
                val updatedChat = if (chat != null && SentOverlay.addressKey(chat.address) == key) {
                    chat.copy(messages = chat.messages.filterNot { it.id == message.id })
                } else {
                    chat
                }
                st.copy(chat = updatedChat).withDisplayed()
            }
            _events.tryEmit(MessagesEvent.Message("已删除短信"))
            return
        }
        viewModelScope.launch {
            val result = io { repository.deleteMessage(message.id) }
            result.onSuccess {
                _state.update { st ->
                    val chat = st.chat
                    val updatedChat = if (chat != null) {
                        chat.copy(messages = chat.messages.filterNot { it.id == message.id })
                    } else {
                        null
                    }
                    st.copy(chat = updatedChat)
                }
                loadConversations(showLoading = false)
                _events.tryEmit(MessagesEvent.Message("已删除短信"))
            }.onFailure { e ->
                _events.tryEmit(MessagesEvent.Message(errorMessage(e, "删除失败，请稍后重试")))
            }
        }
    }

    // ---------- 工具 ----------

    private fun errorMessage(error: Throwable, fallback: String): String = when (error) {
        is MessageWriteException -> error.message ?: fallback
        is SecurityException -> "没有操作短信的权限，请在系统设置中允许后重试"
        else -> fallback
    }

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val PREFS_NAME = "messages_prefs"
        private const val KEY_PERMISSION_REQUESTED = "permission_requested"
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val SEARCH_LIMIT = 50

        fun factory(repository: MessagesRepository, appContext: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MessagesViewModel(repository, appContext.applicationContext)
            }
        }
    }
}
