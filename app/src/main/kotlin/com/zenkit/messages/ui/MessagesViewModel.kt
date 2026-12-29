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
import com.zenkit.messages.data.SentOverlayCodec
import com.zenkit.messages.domain.contacts.RecipientSuggestions
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.search.ConversationSearch
import com.zenkit.messages.domain.sms.SendToRequest
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.sms.VerificationCode
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.receiver.SmsRefreshBus
import com.zenkit.messages.receiver.SmsSendResultBus
import java.util.UUID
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
    private val pinnedKeys = HashSet<String>()
    private val _state = MutableStateFlow(MessagesUiState())
    val state: StateFlow<MessagesUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MessagesEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MessagesEvent> = _events.asSharedFlow()

    private var loadJob: Job? = null
    private var chatJob: Job? = null
    private var searchJob: Job? = null
    private var searchOffset = 0

    /** 系统短信库最后一次加载出的会话，叠加本地状态后再展示。 */
    private var baseConversations: List<ConversationSummary> = emptyList()

    /** 非默认短信应用发出的短信：按规范化号码分组的本地叠加层（持久化在应用私有存储中）。 */
    private val localSent = LinkedHashMap<String, MutableList<SmsMessage>>()
    private val overlayNames = HashMap<String, String>()
    private var nextLocalId = -1L

    /** 发送回执 token -> 本地叠加层消息 id；仅在等待回执期间有效。 */
    private val pendingLocalTokens = HashMap<String, Long>()
    private val failedTokens = HashSet<String>()

    /** 外部 SENDTO/SEND 打开新建短信的待处理请求（等核心权限就绪后应用）。 */
    private var pendingCompose: SendToRequest? = null

    /** 本次会话内已打开过的会话，用于乐观清除未读（非默认应用无法改写系统已读位）。 */
    private val readCleared = HashSet<String>()

    init {
        pinnedKeys += prefs.getStringSet(KEY_PINNED, emptySet()).orEmpty()
        restoreLocalSent()
        _state.update {
            it.copy(
                pinnedKeys = pinnedKeys.toSet(),
                isDefaultSms = MessagesPermissions.isDefaultSmsApp(appContext),
            )
        }
        viewModelScope.launch {
            SmsRefreshBus.events.collect {
                if (_state.value.permission == PermissionUiState.GRANTED) {
                    loadConversations(showLoading = false)
                    val current = _state.value
                    if (current.screen == MessagesScreen.CHAT && current.chat != null) {
                        refreshChat(showLoading = false)
                    }
                    restartSearchIfActive()
                }
            }
        }
        viewModelScope.launch {
            SmsSendResultBus.events.collect { event ->
                val reason = event.status.failureReason()
                if (reason != null) {
                    if (failedTokens.add(event.token)) {
                        val localId = pendingLocalTokens[event.token]
                        if (localId != null) {
                            markLocalFailed(localId)
                        }
                        _events.tryEmit(MessagesEvent.Message("短信发送失败：$reason"))
                    }
                } else {
                    pendingLocalTokens.remove(event.token)
                }
            }
        }
    }

    /** 每次回到前台调用：同步权限状态与默认短信角色，并按需刷新列表/会话。 */
    fun onResume() {
        val defaultSms = MessagesPermissions.isDefaultSmsApp(appContext)
        if (MessagesPermissions.hasCore(appContext)) {
            val wasGranted = _state.value.permission == PermissionUiState.GRANTED
            _state.update { it.copy(permission = PermissionUiState.GRANTED, isDefaultSms = defaultSms) }
            if (!wasGranted || _state.value.simOptions.isEmpty()) loadSimOptions()
            if (loadJob?.isActive != true) {
                loadConversations(showLoading = !wasGranted)
            }
            val current = _state.value
            if (current.screen == MessagesScreen.CHAT && current.chat != null && chatJob?.isActive != true) {
                refreshChat(showLoading = false)
            }
            if (!wasGranted) consumePendingCompose()
        } else {
            val requested = prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
            _state.update {
                it.copy(
                    permission = if (requested) PermissionUiState.DENIED else PermissionUiState.ONBOARDING,
                    isDefaultSms = defaultSms,
                )
            }
        }
    }

    fun requestPermission() {
        _events.tryEmit(MessagesEvent.RequestPermission)
    }

    fun requestDefaultSms() {
        _events.tryEmit(MessagesEvent.RequestDefaultSms)
    }

    /** 系统权限弹窗返回后调用（必需权限通过即可进入，可选权限被拒不阻塞）。 */
    fun onPermissionResult() {
        prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
        val defaultSms = MessagesPermissions.isDefaultSmsApp(appContext)
        if (MessagesPermissions.hasCore(appContext)) {
            val wasGranted = _state.value.permission == PermissionUiState.GRANTED
            _state.update { it.copy(permission = PermissionUiState.GRANTED, isDefaultSms = defaultSms) }
            if (!wasGranted) {
                loadConversations(showLoading = true)
                loadSimOptions()
                consumePendingCompose()
            }
        } else {
            _state.update { it.copy(permission = PermissionUiState.DENIED, isDefaultSms = defaultSms) }
        }
    }

    fun refresh() {
        if (_state.value.permission != PermissionUiState.GRANTED) return
        loadConversations(showLoading = _state.value.conversations.isEmpty())
    }

    /** 处理外部 SENDTO / SEND Intent；权限未就绪时先暂存。 */
    fun handleSendTo(request: SendToRequest) {
        pendingCompose = request
        if (_state.value.permission == PermissionUiState.GRANTED) consumePendingCompose()
    }

    private fun consumePendingCompose() {
        val request = pendingCompose ?: return
        pendingCompose = null
        openCompose(request)
    }

    private fun openCompose(request: SendToRequest) {
        searchJob?.cancel()
        _state.update {
            it.copy(
                screen = MessagesScreen.CHAT,
                actionSheet = null,
                confirm = null,
                contactPickerOpen = false,
                query = "",
                filteredConversations = it.conversations,
                searchHits = emptyList(),
                searchingMessages = false,
                searchHasMore = false,
                loadingMoreSearch = false,
                chat = ChatUiState(
                    isNew = true,
                    loading = false,
                    address = request.address,
                    draft = request.body,
                ),
            )
        }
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
        searchOffset = 0
        if (query.isBlank()) {
            _state.update {
                it.copy(
                    searchHits = emptyList(),
                    searchingMessages = false,
                    searchHasMore = false,
                    loadingMoreSearch = false,
                )
            }
            return
        }
        _state.update {
            it.copy(
                searchHits = emptyList(),
                searchingMessages = true,
                searchHasMore = false,
                loadingMoreSearch = false,
            )
        }
        launchSearch(query.trim(), debounce = true)
    }

    fun clearQuery() = onQueryChange("")

    private fun restartSearchIfActive() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        searchOffset = 0
        _state.update { it.copy(searchingMessages = true, searchHasMore = false, loadingMoreSearch = false) }
        launchSearch(query, debounce = false)
    }

    private fun launchSearch(query: String, debounce: Boolean) {
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            val result = io { repository.searchMessages(query, SEARCH_LIMIT + 1, 0) }
            result.onSuccess { hits ->
                if (_state.value.query.trim() == query) {
                    searchOffset = minOf(hits.size, SEARCH_LIMIT)
                    _state.update {
                        it.copy(
                            searchHits = hits.take(SEARCH_LIMIT),
                            searchingMessages = false,
                            searchHasMore = hits.size > SEARCH_LIMIT,
                            loadingMoreSearch = false,
                        )
                    }
                }
            }.onFailure { e ->
                if (e is SecurityException) {
                    _state.update {
                        it.copy(
                            permission = PermissionUiState.DENIED,
                            searchingMessages = false,
                            loadingMoreSearch = false,
                        )
                    }
                } else if (_state.value.query.trim() == query) {
                    _state.update {
                        it.copy(
                            searchHits = emptyList(),
                            searchingMessages = false,
                            searchHasMore = false,
                            loadingMoreSearch = false,
                        )
                    }
                }
            }
        }
    }

    fun loadMoreSearch() {
        val current = _state.value
        val query = current.query.trim()
        if (query.isEmpty() || current.searchingMessages || current.loadingMoreSearch || !current.searchHasMore) return
        val offset = searchOffset
        _state.update { it.copy(loadingMoreSearch = true) }
        searchJob = viewModelScope.launch {
            val result = io { repository.searchMessages(query, SEARCH_LIMIT + 1, offset) }
            result.onSuccess { hits ->
                if (_state.value.query.trim() != query) return@onSuccess
                searchOffset = offset + minOf(hits.size, SEARCH_LIMIT)
                _state.update {
                    it.copy(
                        searchHits = SearchPaging.merge(it.searchHits, hits.take(SEARCH_LIMIT)),
                        searchHasMore = hits.size > SEARCH_LIMIT,
                        loadingMoreSearch = false,
                    )
                }
            }.onFailure { e ->
                if (e is SecurityException) {
                    _state.update { it.copy(permission = PermissionUiState.DENIED, loadingMoreSearch = false) }
                } else {
                    _state.update { it.copy(loadingMoreSearch = false) }
                    _events.tryEmit(MessagesEvent.Message("加载更多失败，请稍后重试"))
                }
            }
        }
    }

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
        val ordered = ConversationOrder.sort(merged, pinnedKeys)
        return copy(
            conversations = ordered,
            filteredConversations = ConversationSearch.filter(ordered, query),
            recentRecipients = RecipientSuggestions.recent(ordered, RECENT_RECIPIENT_LIMIT),
            pinnedKeys = pinnedKeys.toSet(),
        )
    }

    // ---------- 草稿与本地叠加层持久化 ----------

    private fun draftKey(address: String) = KEY_DRAFT_PREFIX + ConversationOrder.key(address)

    private fun loadDraft(address: String): String =
        if (address.isBlank()) "" else prefs.getString(draftKey(address), "").orEmpty()

    private fun saveDraft(address: String, text: String) {
        if (address.isBlank()) return
        val key = draftKey(address)
        if (text.isEmpty()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, text).apply()
        }
    }

    private fun restoreLocalSent() {
        localSent.clear()
        overlayNames.clear()
        pendingLocalTokens.clear()
        val raw = prefs.getString(KEY_LOCAL_SENT, null) ?: return
        val messages = runCatching { SentOverlayCodec.decode(raw) }.getOrDefault(emptyList())
        for (message in messages) {
            val key = SentOverlay.addressKey(message.address)
            localSent.getOrPut(key) { ArrayList() } += message
            if (message.id <= nextLocalId) nextLocalId = message.id - 1
        }
    }

    private fun persistLocalOverlay() {
        val all = localSent.values.flatten()
        if (all.isEmpty()) {
            prefs.edit().remove(KEY_LOCAL_SENT).apply()
        } else {
            prefs.edit().putString(KEY_LOCAL_SENT, SentOverlayCodec.encode(all)).apply()
        }
    }

    /** 发送回执失败：撤回尚未真正发出的本地叠加层消息，避免界面误以为发送成功。 */
    private fun markLocalFailed(localId: Long) {
        pendingLocalTokens.values.removeAll { it == localId }
        var changed = false
        val iterator = localSent.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.removeAll { it.id == localId }) {
                changed = true
                if (entry.value.isEmpty()) iterator.remove()
            }
        }
        if (!changed) return
        persistLocalOverlay()
        _state.update { st ->
            val chat = st.chat
            val updatedChat = if (chat != null && chat.messages.any { it.id == localId }) {
                chat.copy(messages = chat.messages.filterNot { it.id == localId })
            } else {
                chat
            }
            st.copy(chat = updatedChat).withDisplayed()
        }
    }

    // ---------- 多 SIM ----------

    private fun loadSimOptions() {
        viewModelScope.launch {
            val result = io { repository.loadSimOptions() }
            result.onSuccess { options ->
                val saved = prefs.getInt(KEY_SIM, -1)
                val selected = if (options.size > 1 && options.any { it.subscriptionId == saved }) saved else null
                _state.update { it.copy(simOptions = options, selectedSimId = selected) }
            }
        }
    }

    fun selectSim(subscriptionId: Int?) {
        prefs.edit().putInt(KEY_SIM, subscriptionId ?: -1).apply()
        _state.update { st ->
            st.copy(selectedSimId = if (st.simOptions.size > 1) subscriptionId else null)
        }
    }

    private fun selectedSubscription(): Int? =
        if (_state.value.simOptions.size > 1) _state.value.selectedSimId else null

    // ---------- 通讯录选择 ----------

    fun openContactPicker() {
        _state.update { it.copy(contactPickerOpen = true, contactQuery = "", contactsLoading = true) }
        viewModelScope.launch {
            val result = io { repository.loadContacts() }
            result.onSuccess { list ->
                _state.update { it.copy(contacts = list, contactsLoading = false) }
            }.onFailure {
                _state.update { it.copy(contacts = emptyList(), contactsLoading = false) }
            }
        }
    }

    fun closeContactPicker() {
        _state.update { it.copy(contactPickerOpen = false, contactQuery = "") }
    }

    fun onContactQueryChange(query: String) {
        _state.update { it.copy(contactQuery = query) }
    }

    fun pickContact(contact: ContactItem) {
        pickRecipient(contact.number, contact.name)
        closeContactPicker()
    }

    /** 从最近联系人等快捷入口填入收件人（保留联系人名称）。 */
    fun pickRecipient(address: String, name: String?) {
        _state.update { st ->
            val chat = st.chat ?: return@update st
            if (!chat.isNew || chat.sending) return@update st
            st.copy(
                contactPickerOpen = false,
                contactQuery = "",
                chat = chat.copy(address = address, contactName = name),
            )
        }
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
                searchHasMore = false,
                loadingMoreSearch = false,
                chat = ChatUiState(
                    threadId = conversation.threadId,
                    address = conversation.address,
                    contactName = conversation.contactName,
                    isNew = false,
                    loading = true,
                    focusMessageId = focusMessageId,
                    draft = loadDraft(conversation.address),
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
                searchHasMore = false,
                loadingMoreSearch = false,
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
        val chat = _state.value.chat ?: return
        if (chat.sending) return
        saveDraft(chat.address, text)
        _state.update { st ->
            val cur = st.chat ?: return@update st
            if (cur.sending) return@update st
            st.copy(chat = cur.copy(draft = text))
        }
    }

    fun retryChat() {
        refreshChat(showLoading = true)
    }

    fun onRecipientChange(text: String) {
        _state.update { st ->
            val chat = st.chat ?: return@update st
            if (!chat.isNew || chat.sending) return@update st
            st.copy(chat = chat.copy(address = text, contactName = null))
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
            val token = UUID.randomUUID().toString()
            val subscriptionId = selectedSubscription()
            val result = io {
                val outcome = repository.sendSms(recipient, body, token, subscriptionId)
                val name = chat.contactName ?: if (outcome.persisted) repository.resolveContactName(recipient) else null
                outcome to name
            }
            result.onSuccess { (outcome, name) ->
                val key = SentOverlay.addressKey(recipient)
                val threadId = outcome.threadId ?: chat.threadId
                clearDraftFor(recipient, chat.address)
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
                    pendingLocalTokens[token] = local.id
                    persistLocalOverlay()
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

    private fun clearDraftFor(recipient: String, originalAddress: String) {
        saveDraft(recipient, "")
        if (ConversationOrder.key(originalAddress) != ConversationOrder.key(recipient)) {
            saveDraft(originalAddress, "")
        }
    }

    /** 重发系统中标记为失败的短信：发送成功后尽量删除原失败记录，非默认应用降级为本地叠加层记录。 */
    fun resendMessage(message: SmsMessage) {
        if (!message.isFailed) return
        val recipient = message.address.trim()
        val body = message.body.trim()
        SmsRules.recipientError(recipient)?.let {
            _events.tryEmit(MessagesEvent.Message(it))
            return
        }
        SmsRules.bodyError(body)?.let {
            _events.tryEmit(MessagesEvent.Message(it))
            return
        }
        val chat = _state.value.chat
        if (chat?.sending == true) return
        _state.update { st -> st.chat?.let { st.copy(chat = it.copy(sending = true)) } ?: st }
        viewModelScope.launch {
            val token = UUID.randomUUID().toString()
            val subscriptionId = selectedSubscription()
            val result = io {
                val outcome = repository.sendSms(recipient, body, token, subscriptionId)
                if (outcome.persisted) runCatching { repository.deleteMessage(message.id) }
                val name = chat?.contactName ?: if (outcome.persisted) repository.resolveContactName(recipient) else null
                outcome to name
            }
            result.onSuccess { (outcome, name) ->
                val key = SentOverlay.addressKey(recipient)
                if (outcome.persisted) {
                    _state.update { st ->
                        val cur = st.chat ?: return@update st
                        st.copy(chat = cur.copy(sending = false, messages = cur.messages.filterNot { it.id == message.id }))
                    }
                    refreshChat(showLoading = false)
                    loadConversations(showLoading = false)
                } else {
                    val local = SmsMessage(
                        id = nextLocalId--,
                        threadId = outcome.threadId ?: message.threadId,
                        address = recipient,
                        body = body,
                        date = System.currentTimeMillis(),
                        direction = SmsDirection.SENT,
                        read = true,
                    )
                    localSent.getOrPut(key) { ArrayList() } += local
                    if (name != null) overlayNames[key] = name
                    pendingLocalTokens[token] = local.id
                    persistLocalOverlay()
                    _state.update { st ->
                        val cur = st.chat?.let {
                            it.copy(
                                sending = false,
                                messages = SentOverlay.mergeMessages(
                                    it.messages.filterNot { m -> m.id == message.id },
                                    listOf(local),
                                ),
                            )
                        }
                        if (cur != null) st.copy(chat = cur).withDisplayed() else st.withDisplayed()
                    }
                }
                val suffix = if (outcome.parts > 1) "，分 ${outcome.parts} 条发送" else ""
                _events.tryEmit(MessagesEvent.Message("短信已重新发送$suffix"))
            }.onFailure { e ->
                _state.update { st ->
                    st.chat?.let { st.copy(chat = it.copy(sending = false)) } ?: st
                }
                _events.tryEmit(MessagesEvent.Message(errorMessage(e, "重新发送失败，请稍后重试")))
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

    /** 长按短信中的验证码：仅当正文里确实能提取到验证码时复制。 */
    fun copyActionSheetCode() {
        val target = _state.value.actionSheet as? LongPressTarget.MessageItem ?: return
        val code = VerificationCode.extract(target.message.body) ?: return
        _state.update { it.copy(actionSheet = null) }
        val clipboard = appContext.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            _events.tryEmit(MessagesEvent.Message("无法访问剪贴板"))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("验证码", code))
        _events.tryEmit(MessagesEvent.Message("已复制验证码 $code"))
    }

    /** 置顶 / 取消置顶会话（保存在应用私有存储中）。 */
    fun togglePin(conversation: ConversationSummary) {
        val key = ConversationOrder.key(conversation.address)
        val nowPinned = if (key in pinnedKeys) {
            pinnedKeys.remove(key)
            false
        } else {
            pinnedKeys.add(key)
            true
        }
        prefs.edit().putStringSet(KEY_PINNED, HashSet(pinnedKeys)).apply()
        _state.update {
            it.copy(actionSheet = null, pinnedKeys = pinnedKeys.toSet()).withDisplayed()
        }
        _events.tryEmit(MessagesEvent.Message(if (nowPinned) "已置顶会话" else "已取消置顶"))
    }

    /** 当前长按的会话是否已置顶。 */
    fun isPinned(address: String): Boolean = ConversationOrder.key(address) in pinnedKeys

    fun requestDeleteActionSheetTarget() {        val target = _state.value.actionSheet ?: return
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
                val address = _state.value.chat?.address
                if (address != null) saveDraft(address, "")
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
        persistLocalOverlay()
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
                    if (local != null) {
                        localSent[key] = local
                        persistLocalOverlay()
                    }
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
            persistLocalOverlay()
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
        private const val KEY_PINNED = "pinned_keys"
        private const val KEY_LOCAL_SENT = "local_sent_overlay"
        private const val KEY_SIM = "selected_subscription_id"
        private const val KEY_DRAFT_PREFIX = "draft_"
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val SEARCH_LIMIT = 50
        private const val RECENT_RECIPIENT_LIMIT = 5

        fun factory(repository: MessagesRepository, appContext: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MessagesViewModel(repository, appContext.applicationContext)
            }
        }
    }
}
