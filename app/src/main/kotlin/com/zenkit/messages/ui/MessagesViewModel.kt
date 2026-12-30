package com.zenkit.messages.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.messages.data.ContactPhotoCache
import com.zenkit.messages.data.LocalRulesStore
import com.zenkit.messages.data.MessageWriteException
import com.zenkit.messages.data.MessagesRepository
import com.zenkit.messages.data.ScheduledSendScheduler
import com.zenkit.messages.data.ScheduledSendStore
import com.zenkit.messages.data.SentOverlayCodec
import com.zenkit.messages.data.SmsSendOutcome
import com.zenkit.messages.domain.backup.BackupCodec
import com.zenkit.messages.domain.backup.BackupData
import com.zenkit.messages.domain.backup.BackupImportRules
import com.zenkit.messages.domain.classify.CategoryOverrides
import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.classify.NotificationGrouping
import com.zenkit.messages.domain.classify.NotificationKind
import com.zenkit.messages.domain.classify.OtpCodeEntry
import com.zenkit.messages.domain.classify.OtpCodes
import com.zenkit.messages.domain.contacts.ContactActions
import com.zenkit.messages.domain.contacts.ContactGrouping
import com.zenkit.messages.domain.contacts.RecipientSuggestions
import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.favorite.FavoriteMessages
import com.zenkit.messages.domain.favorite.FavoriteMessagesCodec
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockRules
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.schedule.ScheduledSendRules
import com.zenkit.messages.domain.search.ConversationSearch
import com.zenkit.messages.domain.settings.MessagesSettings
import com.zenkit.messages.domain.sms.SendToRequest
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.sms.VerificationCode
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.domain.trash.DeletedSms
import com.zenkit.messages.domain.trash.RecentlyDeletedCodec
import com.zenkit.messages.domain.trash.RecentlyDeletedRules
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.receiver.SmsRefreshBus
import com.zenkit.messages.receiver.SmsSendResultBus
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
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private data class BackupMessageRestore(
    val restored: Int,
    val duplicates: Int,
    val failed: Int,
    val skippedNoDefault: Int = 0,
)

private data class BackupImportSummary(
    val settings: MessagesSettings,
    val overrides: CategoryOverrides,
    val pinnedKeys: LinkedHashSet<String>,
    val archivedKeys: LinkedHashSet<String>,
    val scheduled: List<ScheduledMessage>,
    val favorites: List<FavoriteMessage>,
    val restore: BackupMessageRestore,
    val expiredScheduled: Int,
)

class MessagesViewModel(
    private val repository: MessagesRepository,
    private val appContext: Context,
) : ViewModel() {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val rulesStore = LocalRulesStore(appContext)
    private val scheduledStore = ScheduledSendStore(appContext)
    private val pinnedKeys = HashSet<String>()
    private val archivedKeys = HashSet<String>()
    private val favorites = ArrayList<FavoriteMessage>()
    private val _state = MutableStateFlow(MessagesUiState())
    val state: StateFlow<MessagesUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MessagesEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MessagesEvent> = _events.asSharedFlow()

    private var loadJob: Job? = null
    private var chatJob: Job? = null
    private var searchJob: Job? = null
    private var contactsRefreshJob: Job? = null
    private var contactsPermissionGranted: Boolean? = null

    private val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleContactsRefresh()
        }
    }
    private var searchOffset = 0
    private var autoDeleteRunning = false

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
        archivedKeys += ConversationSelection.normalizeKeys(prefs.getStringSet(KEY_ARCHIVED, emptySet()).orEmpty())
        favorites += FavoriteMessagesCodec.decode(prefs.getString(KEY_FAVORITES, null))
        restoreLocalSent()
        val settings = rulesStore.load()
        val overrides = CategoryOverrides.decode(prefs.getStringSet(LocalRulesStore.KEY_CATEGORY_OVERRIDES, emptySet()))
        val rawTrash = RecentlyDeletedCodec.decode(prefs.getString(LocalRulesStore.KEY_TRASH, null))
        val trash = RecentlyDeletedRules.purgeExpired(rawTrash, System.currentTimeMillis())
        if (trash.size != rawTrash.size) persistTrash(trash)
        runCatching { ScheduledSendScheduler.rescheduleAll(appContext) }
        val scheduled = ScheduledSendRules.upcoming(scheduledStore.load(), System.currentTimeMillis())
        _state.update {
            it.copy(
                pinnedKeys = pinnedKeys.toSet(),
                archivedKeys = archivedKeys.toSet(),
                favorites = favorites.toList(),
                isDefaultSms = MessagesPermissions.isDefaultSmsApp(appContext),
                settings = settings,
                scheduledMessages = scheduled,
                categoryOverrides = overrides,
                trash = trash,
            )
        }
        contactsPermissionGranted = MessagesPermissions.hasContacts(appContext)
        registerContactsObserver()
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
        syncContactsPermission()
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
            reloadPickerTabAfterPermission()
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

    override fun onCleared() {
        contactsRefreshJob?.cancel()
        runCatching { appContext.contentResolver.unregisterContentObserver(contactsObserver) }
        super.onCleared()
    }

    private fun registerContactsObserver() {
        val resolver = appContext.contentResolver
        listOf(
            ContactsContract.Contacts.CONTENT_URI,
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            CallLog.Calls.CONTENT_URI,
        ).forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, true, contactsObserver) }
        }
    }

    /** 联系人权限状态变化后清空缓存并重置选择器缓存标记。 */
    private fun syncContactsPermission() {
        val granted = MessagesPermissions.hasContacts(appContext)
        val previous = contactsPermissionGranted
        contactsPermissionGranted = granted
        if (previous != null && previous != granted) {
            repository.invalidateContactCache()
            ContactPhotoCache.invalidate()
            _state.update { it.copy(contactsLoaded = false, callsLoaded = false, groupsLoaded = false) }
        }
    }

    /** 通讯录 / 通话记录变更后防抖刷新，避免批量写入时频繁重载。 */
    private fun scheduleContactsRefresh() {
        if (_state.value.permission != PermissionUiState.GRANTED) return
        contactsRefreshJob?.cancel()
        contactsRefreshJob = viewModelScope.launch {
            delay(CONTACTS_REFRESH_DEBOUNCE_MS)
            repository.invalidateContactCache()
            ContactPhotoCache.invalidate()
            val st = _state.value
            val hasContacts = MessagesPermissions.hasContacts(appContext)
            val hasCallLog = MessagesPermissions.hasCallLog(appContext)
            _state.update { it.copy(contactsLoaded = false, callsLoaded = false, groupsLoaded = false) }
            if (st.contactPickerOpen) {
                when (st.contactTab) {
                    ContactPickerTab.CALLS -> if (hasCallLog) loadCallsIfNeeded()
                    ContactPickerTab.GROUPS -> if (hasContacts) loadGroupsIfNeeded()
                    ContactPickerTab.CONTACTS -> if (hasContacts) loadContactsIfNeeded()
                }
            }
            if (hasContacts) {
                loadConversations(showLoading = false)
                val chat = _state.value.chat
                if (chat != null && !chat.isNew) {
                    val resolved = io { repository.resolveContactName(chat.address) }
                    if (resolved.isSuccess) {
                        val name = resolved.getOrNull()
                        _state.update { cur ->
                            val currentChat = cur.chat ?: return@update cur
                            if (currentChat.isNew ||
                                SentOverlay.addressKey(currentChat.address) != SentOverlay.addressKey(chat.address)
                            ) {
                                cur
                            } else {
                                cur.copy(chat = currentChat.copy(contactName = name))
                            }
                        }
                    }
                }
                restartSearchIfActive()
            }
        }
    }

    fun requestPermission() {
        _events.tryEmit(MessagesEvent.RequestPermission)
    }

    fun requestDefaultSms() {
        _events.tryEmit(MessagesEvent.RequestDefaultSms)
    }

    /** 申请指定可选权限（联系人选择器、通知开关等场景使用）。 */
    fun requestPermissions(permissions: List<String>) {
        if (permissions.isEmpty()) return
        _events.tryEmit(MessagesEvent.RequestPermissions(permissions))
    }

    /** 系统权限弹窗返回后调用（必需权限通过即可进入，可选权限被拒不阻塞）。 */
    fun onPermissionResult() {
        prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
        val defaultSms = MessagesPermissions.isDefaultSmsApp(appContext)
        syncContactsPermission()
        if (MessagesPermissions.hasCore(appContext)) {
            val wasGranted = _state.value.permission == PermissionUiState.GRANTED
            _state.update { it.copy(permission = PermissionUiState.GRANTED, isDefaultSms = defaultSms) }
            if (!wasGranted) {
                loadConversations(showLoading = true)
                loadSimOptions()
                consumePendingCompose()
            }
            reloadPickerTabAfterPermission()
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
                maybeAutoDelete()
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
        val rules = settings.blockRules
        val blocked = ArrayList<BlockedEntry>()
        val visible = ArrayList<ConversationSummary>(ordered.size)
        val archived = ArrayList<ConversationSummary>()
        for (summary in ordered) {
            val category = categoryOverrides.categoryFor(summary.address, summary.snippet, summary.contactName, summary.latestMessageId)
            val reason = if (rules.active) {
                rules.match(summary.address, summary.snippet, summary.contactName, category, checkUnknown = true)
            } else {
                null
            }
            when {
                reason != null -> blocked += BlockedEntry(summary, reason)
                ConversationSelection.keyOf(summary.address) in archivedKeys -> archived += summary
                else -> visible += summary
            }
        }
        val messages: List<ConversationSummary>
        val notifications: List<ConversationSummary>
        if (settings.splitTabs) {
            val (m, n) = visible.partition {
                categoryOverrides.categoryFor(it.address, it.snippet, it.contactName, it.latestMessageId) == MessageCategory.MESSAGE
            }
            messages = m
            notifications = n
        } else {
            messages = visible
            notifications = emptyList()
        }
        val filtered = ConversationSearch.filter(visible, query)
        val groups = NotificationGrouping.group(notifications)
        val latestOtp = if (settings.splitTabs) OtpCodes.latest(groups) else null
        val allKnown = visible + archived
        return copy(
            conversations = visible,
            filteredConversations = filtered,
            messageConversations = messages,
            notificationGroups = groups,
            latestOtp = latestOtp,
            blockedEntries = blocked,
            recentRecipients = RecipientSuggestions.recent(visible, RECENT_RECIPIENT_LIMIT),
            pinnedKeys = pinnedKeys.toSet(),
            archivedKeys = archivedKeys.toSet(),
            archivedConversations = archived,
            selectedConversationKeys = ConversationSelection.prune(selectedConversationKeys, allKnown),
        )
    }

    // ---------- 自动删除 ----------

    private fun maybeAutoDelete() {
        if (autoDeleteRunning) return
        val policy = _state.value.settings.autoDelete
        if (!policy.active) return
        if (!MessagesPermissions.isDefaultSmsApp(appContext)) return
        val day = System.currentTimeMillis() / AutoDeletePolicy.DAY_MS
        if (prefs.getLong(LocalRulesStore.KEY_AUTO_DELETE_DAY, -1L) == day) return
        autoDeleteRunning = true
        viewModelScope.launch {
            val result = io {
                val now = System.currentTimeMillis()
                var deleted = 0
                val overrides = _state.value.categoryOverrides
                val list = repository.loadConversations()
                for (summary in list) {
                    val messages = runCatching { repository.loadMessages(summary.threadId, summary.address) }.getOrDefault(emptyList())
                    for (message in messages) {
                        val category = overrides.categoryFor(message.address, message.body, summary.contactName, message.id)
                        if (policy.shouldDelete(message.body, message.date, category, now)) {
                            if (runCatching { repository.deleteMessage(message.id) }.isSuccess) deleted++
                        }
                    }
                }
                deleted
            }
            prefs.edit().putLong(LocalRulesStore.KEY_AUTO_DELETE_DAY, day).apply()
            result.onSuccess { count ->
                if (count > 0) {
                    loadConversations(showLoading = false)
                    restartSearchIfActive()
                    _events.tryEmit(MessagesEvent.Message("已按规则自动删除 $count 条短信"))
                }
            }
            autoDeleteRunning = false
        }
    }

    // ---------- 备份与恢复 ----------

    fun requestExportBackup() {
        val stamp = LocalDateTime.now().format(BACKUP_NAME_FORMAT)
        _events.tryEmit(MessagesEvent.RequestExportBackup("messages-backup-$stamp.json"))
    }

    fun requestImportBackup() {
        _events.tryEmit(MessagesEvent.RequestImportBackup)
    }

    fun exportBackup(uri: Uri, resolver: ContentResolver) {
        val overrides = _state.value.categoryOverrides
        val pinned = pinnedKeys.toList()
        viewModelScope.launch {
            val result = io {
                val messages = repository.exportMessages(BackupCodec.MAX_MESSAGES)
                val data = BackupData(
                    exportedAt = System.currentTimeMillis(),
                    settings = rulesStore.load(),
                    overrides = overrides,
                    pinnedKeys = pinned,
                    archivedKeys = archivedKeys.toList(),
                    scheduledMessages = scheduledStore.load(),
                    messages = messages,
                    favorites = FavoriteMessages.sorted(favorites),
                )
                val bytes = BackupCodec.encode(data).toByteArray(Charsets.UTF_8)
                val stream = resolver.openOutputStream(uri) ?: throw IllegalStateException("无法写入备份文件")
                stream.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                messages.size to bytes.size
            }
            result.onSuccess { (count, size) ->
                _events.tryEmit(MessagesEvent.Message("已导出备份：设置、收藏与 $count 条短信（${size / 1024} KB）"))
            }.onFailure {
                _events.tryEmit(MessagesEvent.Message("导出备份失败，请检查存储位置是否可用"))
            }
        }
    }

    fun importBackup(uri: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            val result = io {
                val raw = resolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    if (bytes.size > BackupCodec.MAX_BYTES) {
                        throw IllegalArgumentException("备份文件过大（上限 20 MB）")
                    }
                    bytes.toString(Charsets.UTF_8)
                } ?: throw IllegalArgumentException("无法读取备份文件")
                val data = BackupCodec.decode(raw)
                val restore = if (MessagesPermissions.isDefaultSmsApp(appContext)) {
                    restoreBackupMessages(data.messages)
                } else {
                    BackupMessageRestore(restored = 0, duplicates = 0, failed = 0, skippedNoDefault = data.messages.size)
                }
                val now = System.currentTimeMillis()
                val upcoming = ScheduledSendRules.upcoming(data.scheduledMessages, now)
                    .take(ScheduledSendRules.MAX_PENDING)
                val expiredScheduled = data.scheduledMessages.size - upcoming.size
                val newPinned = LinkedHashSet<String>()
                data.pinnedKeys.forEach { key ->
                    val normalized = ConversationOrder.key(key)
                    if (normalized.isNotEmpty()) newPinned += normalized
                }
                val newArchived = LinkedHashSet(ConversationSelection.normalizeKeys(data.archivedKeys))
                val newFavorites = FavoriteMessages.sorted(data.favorites).take(FavoriteMessages.MAX_FAVORITES)
                rulesStore.save(data.settings)
                prefs.edit()
                    .putStringSet(LocalRulesStore.KEY_CATEGORY_OVERRIDES, HashSet(data.overrides.encode()))
                    .putStringSet(KEY_PINNED, HashSet(newPinned))
                    .putStringSet(KEY_ARCHIVED, HashSet(newArchived))
                    .putString(KEY_FAVORITES, FavoriteMessagesCodec.encode(newFavorites))
                    .apply()
                scheduledStore.load().forEach { ScheduledSendScheduler.cancel(appContext, it.id) }
                scheduledStore.save(upcoming)
                runCatching { ScheduledSendScheduler.rescheduleAll(appContext) }
                BackupImportSummary(
                    settings = data.settings,
                    overrides = data.overrides,
                    pinnedKeys = newPinned,
                    archivedKeys = newArchived,
                    scheduled = upcoming,
                    favorites = newFavorites,
                    restore = restore,
                    expiredScheduled = expiredScheduled,
                )
            }
            result.onSuccess { summary ->
                pinnedKeys.clear()
                pinnedKeys.addAll(summary.pinnedKeys)
                archivedKeys.clear()
                archivedKeys.addAll(summary.archivedKeys)
                favorites.clear()
                favorites.addAll(summary.favorites)
                _state.update {
                    it.copy(
                        settings = summary.settings,
                        categoryOverrides = summary.overrides,
                        pinnedKeys = pinnedKeys.toSet(),
                        archivedKeys = archivedKeys.toSet(),
                        favorites = summary.favorites,
                        scheduledMessages = summary.scheduled,
                    ).withDisplayed()
                }
                loadConversations(showLoading = false)
                restartSearchIfActive()
                val currentChat = _state.value.chat
                if (currentChat != null && !currentChat.isNew) refreshChat(showLoading = false)
                _events.tryEmit(
                    MessagesEvent.Message(
                        BackupImportRules.summary(
                            restored = summary.restore.restored,
                            duplicates = summary.restore.duplicates,
                            failed = summary.restore.failed,
                            skippedNoDefault = summary.restore.skippedNoDefault,
                            expiredScheduled = summary.expiredScheduled,
                        ),
                    ),
                )
            }.onFailure { e ->
                val text = when (e) {
                    is IllegalArgumentException -> e.message ?: "备份文件格式不正确"
                    is MessageWriteException -> e.message ?: "导入备份失败"
                    else -> "导入备份失败，请检查文件是否可读取"
                }
                _events.tryEmit(MessagesEvent.Message(text))
            }
        }
    }

    private fun restoreBackupMessages(messages: List<SmsMessage>): BackupMessageRestore {
        if (messages.isEmpty()) return BackupMessageRestore(restored = 0, duplicates = 0, failed = 0)
        val existing = repository.exportMessages(BackupCodec.MAX_MESSAGES)
        val missing = BackupImportRules.missingMessages(messages, existing)
        val duplicates = messages.size - missing.size
        var restored = 0
        var failed = 0
        for (message in missing) {
            runCatching {
                repository.restoreMessage(message.address, message.body, message.date, message.direction, message.read)
            }.onSuccess {
                restored++
            }.onFailure {
                failed++
            }
        }
        return BackupMessageRestore(restored = restored, duplicates = duplicates, failed = failed)
    }

    // ---------- 设置 ----------

    private fun updateSettings(transform: (MessagesSettings) -> MessagesSettings) {
        val updated = transform(_state.value.settings)
        rulesStore.save(updated)
        _state.update { it.copy(settings = updated).withDisplayed() }
    }

    fun setSplitTabs(enabled: Boolean) {
        updateSettings { it.copy(splitTabs = enabled) }
        _events.tryEmit(MessagesEvent.Message(if (enabled) "已开启消息与通知分页" else "已关闭分页，全部短信合并展示"))
    }

    fun setSwipeDelete(enabled: Boolean) {
        updateSettings { it.copy(swipeDelete = enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        updateSettings { it.copy(notificationsEnabled = enabled) }
        if (enabled && !MessagesPermissions.hasNotifications(appContext)) {
            _events.tryEmit(MessagesEvent.RequestPermissions(listOf(MessagesPermissions.POST_NOTIFICATIONS)))
        }
        _events.tryEmit(MessagesEvent.Message(if (enabled) "已开启新短信通知" else "已关闭新短信通知"))
    }

    fun setAutoDeleteDays(days: Int?) {
        updateSettings { it.copy(autoDelete = it.autoDelete.copy(byDays = days)) }
        val text = if (days == null) {
            "已关闭按天数自动删除"
        } else {
            "已设置为 $days 天后自动删除"
        }
        _events.tryEmit(MessagesEvent.Message(autoDeleteHint(text)))
    }

    fun setAutoDeleteOtp(enabled: Boolean) {
        updateSettings { it.copy(autoDelete = it.autoDelete.copy(deleteOtp = enabled)) }
        _events.tryEmit(MessagesEvent.Message(autoDeleteHint(if (enabled) "已开启自动删除验证码短信" else "已关闭自动删除验证码短信")))
    }

    fun setAutoDeleteOtpAfter24h(enabled: Boolean) {
        updateSettings { it.copy(autoDelete = it.autoDelete.copy(deleteOtpAfter24h = enabled)) }
        _events.tryEmit(MessagesEvent.Message(autoDeleteHint(if (enabled) "已开启验证码 24 小时后自动删除" else "已关闭验证码 24 小时后自动删除")))
    }

    fun setAutoDeleteNotifications(enabled: Boolean) {
        updateSettings { it.copy(autoDelete = it.autoDelete.copy(deleteNotifications = enabled)) }
        _events.tryEmit(MessagesEvent.Message(autoDeleteHint(if (enabled) "已开启自动删除通知类短信" else "已关闭自动删除通知类短信")))
    }

    private fun autoDeleteHint(text: String): String =
        if (_state.value.settings.autoDelete.active && !_state.value.isDefaultSms) {
            "$text（设为默认短信应用后生效）"
        } else {
            text
        }

    fun addBlockNumber(raw: String): Boolean {
        val normalized = BlockRules.normalizeNumber(raw)
        if (normalized.isEmpty()) {
            _events.tryEmit(MessagesEvent.Message("请输入要拦截的号码"))
            return false
        }
        val current = _state.value.settings.blockRules
        if (normalized in current.numbers) {
            _events.tryEmit(MessagesEvent.Message("该号码已在黑名单中"))
            return false
        }
        updateSettings { it.copy(blockRules = it.blockRules.withNumber(raw)) }
        _events.tryEmit(MessagesEvent.Message("已加入号码黑名单"))
        return true
    }

    fun removeBlockNumber(raw: String) {
        updateSettings { it.copy(blockRules = it.blockRules.withoutNumber(raw)) }
        _events.tryEmit(MessagesEvent.Message("已移出号码黑名单"))
    }

    fun addBlockKeyword(raw: String): Boolean {
        val keyword = raw.trim()
        if (keyword.isEmpty()) {
            _events.tryEmit(MessagesEvent.Message("请输入要拦截的关键字"))
            return false
        }
        if (keyword in _state.value.settings.blockRules.keywords) {
            _events.tryEmit(MessagesEvent.Message("该关键字已存在"))
            return false
        }
        updateSettings { it.copy(blockRules = it.blockRules.withKeyword(keyword)) }
        _events.tryEmit(MessagesEvent.Message("已加入关键字拦截"))
        return true
    }

    fun removeBlockKeyword(raw: String) {
        updateSettings { it.copy(blockRules = it.blockRules.withoutKeyword(raw)) }
        _events.tryEmit(MessagesEvent.Message("已移除关键字拦截"))
    }

    fun addBlockPrefix(raw: String): Boolean {
        val normalized = BlockRules.normalizePrefix(raw)
        if (normalized.isEmpty()) {
            _events.tryEmit(MessagesEvent.Message("请输入号段前缀，如 1069* 或 +852"))
            return false
        }
        val current = _state.value.settings.blockRules
        if (normalized in current.prefixes) {
            _events.tryEmit(MessagesEvent.Message("该号段已在拦截列表中"))
            return false
        }
        updateSettings { it.copy(blockRules = it.blockRules.withPrefix(normalized)) }
        _events.tryEmit(MessagesEvent.Message("已加入号段拦截"))
        return true
    }

    fun removeBlockPrefix(raw: String) {
        updateSettings { it.copy(blockRules = it.blockRules.withoutPrefix(raw)) }
        _events.tryEmit(MessagesEvent.Message("已移除号段拦截"))
    }

    fun setBuiltinKeywords(enabled: Boolean) {
        updateSettings { it.copy(blockRules = it.blockRules.copy(builtinKeywords = enabled)) }
        _events.tryEmit(MessagesEvent.Message(if (enabled) "已开启内置营销词库" else "已关闭内置营销词库"))
    }

    fun setBlockUnknown(enabled: Boolean) {
        updateSettings { it.copy(blockRules = it.blockRules.copy(blockUnknown = enabled)) }
        _events.tryEmit(MessagesEvent.Message(if (enabled) "已开启陌生号码拦截" else "已关闭陌生号码拦截"))
    }

    fun setBlockService(enabled: Boolean) {
        updateSettings { it.copy(blockRules = it.blockRules.copy(blockService = enabled)) }
        _events.tryEmit(MessagesEvent.Message(if (enabled) "已开启服务号拦截" else "已关闭服务号拦截"))
    }

    /** 恢复拦截箱中的会话：加入白名单并从黑名单移除，同时手动标为正常消息。 */
    fun allowBlocked(address: String) {
        updateSettings { it.copy(blockRules = it.blockRules.allow(address)) }
        applyOverrides(_state.value.categoryOverrides.withConversation(address, MessageCategory.MESSAGE))
        _events.tryEmit(MessagesEvent.Message("已恢复并标记为正常消息"))
    }

    // ---------- 页面导航 ----------

    fun selectListTab(tab: ListTab) {
        _state.update { it.copy(listTab = tab) }
    }

    /** 通知页按细分类筛选；null 显示全部通知。 */
    fun selectNotificationFilter(kind: NotificationKind?) {
        _state.update { it.copy(notificationFilter = kind) }
    }

    fun openSettings() {
        _state.update {
            it.copy(
                screen = MessagesScreen.SETTINGS,
                actionSheet = null,
                confirm = null,
                contactPickerOpen = false,
            )
        }
    }

    fun closeSettings() {
        _state.update { it.copy(screen = MessagesScreen.LIST) }
    }

    fun openTrash() {
        val now = System.currentTimeMillis()
        val items = RecentlyDeletedRules.purgeExpired(_state.value.trash, now)
        persistTrash(items)
        _state.update {
            it.copy(
                screen = MessagesScreen.TRASH,
                trash = items,
                actionSheet = null,
                confirm = null,
            )
        }
    }

    fun closeTrash() {
        _state.update { it.copy(screen = MessagesScreen.SETTINGS) }
    }

    fun openBlocked() {
        _state.update { it.copy(screen = MessagesScreen.BLOCKED, actionSheet = null, confirm = null) }
    }

    fun closeBlocked() {
        _state.update { it.copy(screen = MessagesScreen.SETTINGS) }
    }

    // ---------- 分类纠正 ----------

    private fun applyOverrides(overrides: CategoryOverrides) {
        prefs.edit()
            .putStringSet(LocalRulesStore.KEY_CATEGORY_OVERRIDES, HashSet(overrides.encode()))
            .apply()
        _state.update { it.copy(categoryOverrides = overrides).withDisplayed() }
    }

    fun toggleConversationCategory(conversation: ConversationSummary) {
        val current = _state.value.categoryOverrides.categoryFor(
            conversation.address,
            conversation.snippet,
            conversation.contactName,
            conversation.latestMessageId,
        )
        val target = if (current == MessageCategory.MESSAGE) MessageCategory.NOTIFICATION else MessageCategory.MESSAGE
        applyOverrides(_state.value.categoryOverrides.withConversation(conversation.address, target))
        _state.update { it.copy(actionSheet = null) }
        _events.tryEmit(MessagesEvent.Message(if (target == MessageCategory.NOTIFICATION) "已标为通知" else "已标为消息"))
    }

    fun toggleMessageCategory(message: SmsMessage) {
        val chat = _state.value.chat
        val current = _state.value.categoryOverrides.categoryFor(message.address, message.body, chat?.contactName, message.id)
        val target = if (current == MessageCategory.MESSAGE) MessageCategory.NOTIFICATION else MessageCategory.MESSAGE
        applyOverrides(_state.value.categoryOverrides.withMessage(message.id, target))
        _state.update { it.copy(actionSheet = null) }
        _events.tryEmit(MessagesEvent.Message(if (target == MessageCategory.NOTIFICATION) "已标为通知" else "已标为消息"))
    }

    // ---------- 最近删除 ----------

    private fun persistTrash(items: List<DeletedSms>) {
        if (items.isEmpty()) {
            prefs.edit().remove(LocalRulesStore.KEY_TRASH).apply()
        } else {
            prefs.edit().putString(LocalRulesStore.KEY_TRASH, RecentlyDeletedCodec.encode(items)).apply()
        }
    }

    private fun addToTrash(entries: List<DeletedSms>) {
        if (entries.isEmpty()) return
        val now = System.currentTimeMillis()
        val merged = RecentlyDeletedRules.purgeExpired(entries + _state.value.trash, now)
            .sortedByDescending { it.deletedAt }
            .take(MAX_TRASH)
        persistTrash(merged)
        _state.update { it.copy(trash = merged) }
    }

    private fun removeFromTrash(entries: List<DeletedSms>) {
        if (entries.isEmpty()) return
        val remaining = _state.value.trash.filterNot { it in entries }
        persistTrash(remaining)
        _state.update { it.copy(trash = remaining) }
    }

    /** 恢复最近删除中的一条短信：写回系统短信库；本地叠加层消息恢复为本地记录。 */
    fun restoreTrashItem(item: DeletedSms) {
        if (item.localOnly) {
            val key = SentOverlay.addressKey(item.address)
            val local = SmsMessage(
                id = nextLocalId--,
                threadId = null,
                address = item.address,
                body = item.body,
                date = item.date,
                direction = item.direction,
                read = item.read,
            )
            localSent.getOrPut(key) { ArrayList() } += local
            if (!item.contactName.isNullOrBlank()) overlayNames[key] = item.contactName
            persistLocalOverlay()
            removeFromTrash(listOf(item))
            _state.update { it.withDisplayed() }
            _events.tryEmit(MessagesEvent.Message("已恢复短信"))
            return
        }
        viewModelScope.launch {
            val result = io { repository.restoreMessage(item.address, item.body, item.date, item.direction, item.read) }
            result.onSuccess {
                removeFromTrash(listOf(item))
                loadConversations(showLoading = false)
                _events.tryEmit(MessagesEvent.Message("已恢复短信"))
            }.onFailure { e ->
                _events.tryEmit(MessagesEvent.Message(errorMessage(e, "恢复失败，请稍后重试")))
            }
        }
    }

    fun deleteTrashItemPermanently(item: DeletedSms) {
        removeFromTrash(listOf(item))
        _events.tryEmit(MessagesEvent.Message("已彻底删除"))
    }

    fun requestClearTrash() {
        val count = _state.value.trash.size
        if (count == 0) return
        _state.update {
            it.copy(
                confirm = ConfirmDialogState(
                    action = ConfirmAction.CLEAR_TRASH,
                    title = "清空最近删除？",
                    description = "将彻底删除最近删除中的 $count 条短信，无法恢复。",
                    confirmLabel = "清空",
                    destructive = true,
                ),
            )
        }
    }

    private fun clearTrash() {
        persistTrash(emptyList())
        _state.update { it.copy(trash = emptyList(), confirm = null) }
        _events.tryEmit(MessagesEvent.Message("已清空最近删除"))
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

    // ---------- 通讯录选择器 ----------

    fun openContactPicker() {
        _state.update {
            it.copy(
                contactPickerOpen = true,
                contactTab = ContactPickerTab.CONTACTS,
                contactQuery = "",
                selectedContactNumbers = emptyList(),
            )
        }
        loadContactsIfNeeded()
    }

    fun closeContactPicker() {
        _state.update {
            it.copy(
                contactPickerOpen = false,
                contactQuery = "",
                selectedContactNumbers = emptyList(),
            )
        }
    }

    fun selectContactTab(tab: ContactPickerTab) {
        _state.update { it.copy(contactTab = tab) }
        when (tab) {
            ContactPickerTab.CALLS -> loadCallsIfNeeded()
            ContactPickerTab.GROUPS -> loadGroupsIfNeeded()
            ContactPickerTab.CONTACTS -> loadContactsIfNeeded()
        }
    }

    fun onContactQueryChange(query: String) {
        _state.update { it.copy(contactQuery = query) }
    }

    private fun loadContactsIfNeeded() {
        val st = _state.value
        if (st.contactsLoading || st.contactsLoaded) return
        _state.update { it.copy(contactsLoading = true) }
        viewModelScope.launch {
            val result = io { repository.loadContacts() }
            result.onSuccess { list ->
                _state.update { it.copy(contacts = list, contactsLoading = false, contactsLoaded = true) }
            }.onFailure {
                _state.update { it.copy(contactsLoading = false, contactsLoaded = true) }
            }
        }
    }

    private fun loadCallsIfNeeded() {
        val st = _state.value
        if (st.callsLoading || st.callsLoaded) return
        _state.update { it.copy(callsLoading = true) }
        viewModelScope.launch {
            val result = io { ContactGrouping.groupCalls(repository.loadCallLog(CALL_LOG_LIMIT)) }
            result.onSuccess { list ->
                _state.update { it.copy(calls = list, callsLoading = false, callsLoaded = true) }
            }.onFailure {
                _state.update { it.copy(callsLoading = false, callsLoaded = true) }
            }
        }
    }

    private fun loadGroupsIfNeeded() {
        val st = _state.value
        if (st.groupsLoading || st.groupsLoaded) return
        _state.update { it.copy(groupsLoading = true) }
        viewModelScope.launch {
            val result = io { repository.loadContactGroups() }
            result.onSuccess { list ->
                _state.update { it.copy(groups = list, groupsLoading = false, groupsLoaded = true) }
            }.onFailure {
                _state.update { it.copy(groupsLoading = false, groupsLoaded = true) }
            }
        }
    }

    private fun reloadPickerTabAfterPermission() {
        val st = _state.value
        if (!st.contactPickerOpen) return
        when (st.contactTab) {
            ContactPickerTab.CALLS -> {
                if (!MessagesPermissions.hasCallLog(appContext)) return
                _state.update { it.copy(callsLoaded = false) }
                loadCallsIfNeeded()
            }
            ContactPickerTab.GROUPS -> {
                if (!MessagesPermissions.hasContacts(appContext)) return
                _state.update { it.copy(groupsLoaded = false) }
                loadGroupsIfNeeded()
            }
            ContactPickerTab.CONTACTS -> {
                if (!MessagesPermissions.hasContacts(appContext)) return
                _state.update { it.copy(contactsLoaded = false) }
                loadContactsIfNeeded()
            }
        }
    }

    fun toggleContactNumber(number: String) {
        _state.update { it.copy(selectedContactNumbers = ContactGrouping.toggle(it.selectedContactNumbers, number)) }
    }

    fun toggleContactGroup(group: ContactGroupItem) {
        _state.update {
            it.copy(selectedContactNumbers = ContactGrouping.toggleGroup(it.selectedContactNumbers, group.numbers))
        }
    }

    /** 完成选择：把勾选的号码回填到收件人输入框。 */
    fun confirmContactSelection() {
        val st = _state.value
        val selected = st.selectedContactNumbers
        if (selected.isEmpty()) {
            _events.tryEmit(MessagesEvent.Message("请先选择至少一个联系人"))
            return
        }
        val chat = st.chat
        if (chat == null || !chat.isNew || chat.sending) {
            closeContactPicker()
            return
        }
        val name = if (selected.size == 1) {
            val number = selected.first()
            st.contacts.firstOrNull { it.number.trim() == number }?.name
                ?: st.calls.firstOrNull { it.number.trim() == number }?.name
        } else {
            null
        }
        val address = ContactGrouping.composeAddress(selected)
        _state.update {
            it.copy(
                contactPickerOpen = false,
                contactQuery = "",
                selectedContactNumbers = emptyList(),
                chat = (it.chat ?: chat).copy(address = address, contactName = name),
            )
        }
        if (selected.size > 1) {
            _events.tryEmit(MessagesEvent.Message("已填入 ${selected.size} 个收件人"))
        }
    }

    /** 从最近联系人等快捷入口填入收件人（保留联系人名称）。 */
    fun pickRecipient(address: String, name: String?) {
        _state.update { st ->
            val chat = st.chat ?: return@update st
            if (!chat.isNew || chat.sending) return@update st
            st.copy(
                contactPickerOpen = false,
                contactQuery = "",
                selectedContactNumbers = emptyList(),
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

    fun openNotificationGroup(group: com.zenkit.messages.domain.classify.NotificationGroup) {
        openConversation(group.latest)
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

    private data class SentOne(
        val recipient: String,
        val token: String,
        val outcome: SmsSendOutcome?,
        val error: Throwable?,
        val name: String?,
    )

    fun sendMessage() {
        val chat = _state.value.chat ?: return
        if (chat.sending) return
        val body = chat.draft.trim()
        val recipients = if (chat.isNew) SmsRules.recipients(chat.address) else listOf(chat.address.trim())
        if (chat.isNew) {
            SmsRules.recipientError(chat.address)?.let {
                _events.tryEmit(MessagesEvent.Message(it))
                return
            }
        }
        SmsRules.bodyError(body)?.let {
            _events.tryEmit(MessagesEvent.Message(it))
            return
        }
        val multi = chat.isNew && recipients.size > 1
        _state.update { st ->
            st.chat?.let { st.copy(chat = it.copy(sending = true)) } ?: st
        }
        viewModelScope.launch {
            val subscriptionId = selectedSubscription()
            val result = io {
                recipients.map { recipient ->
                    val token = UUID.randomUUID().toString()
                    try {
                        val outcome = repository.sendSms(recipient, body, token, subscriptionId)
                        val name = if (!multi) chat.contactName else null
                        val resolved = name ?: if (outcome.persisted) repository.resolveContactName(recipient) else null
                        SentOne(recipient, token, outcome, null, resolved)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SentOne(recipient, token, null, e, null)
                    }
                }
            }
            result.onSuccess { sent ->
                val ok = sent.filter { it.outcome != null }
                val bad = sent.filter { it.outcome == null }
                if (ok.isEmpty()) {
                    _state.update { st -> st.chat?.let { st.copy(chat = it.copy(sending = false)) } ?: st }
                    val error = bad.firstOrNull()?.error
                    _events.tryEmit(MessagesEvent.Message(errorMessage(error ?: Exception(), "发送失败，请稍后重试")))
                    return@onSuccess
                }
                var localForSingle: SmsMessage? = null
                for (item in ok) {
                    val outcome = item.outcome ?: continue
                    if (!outcome.persisted) {
                        val key = SentOverlay.addressKey(item.recipient)
                        val local = SmsMessage(
                            id = nextLocalId--,
                            threadId = outcome.threadId,
                            address = item.recipient,
                            body = body,
                            date = System.currentTimeMillis(),
                            direction = SmsDirection.SENT,
                            read = true,
                        )
                        localSent.getOrPut(key) { ArrayList() } += local
                        if (item.name != null) overlayNames[key] = item.name
                        pendingLocalTokens[item.token] = local.id
                        if (!multi) localForSingle = local
                    }
                }
                persistLocalOverlay()
                for (recipient in recipients) clearDraftFor(recipient, chat.address)

                val first = ok.first()
                val firstOutcome = first.outcome ?: return@onSuccess
                if (!multi) {
                    if (firstOutcome.persisted) {
                        _state.update { st ->
                            val cur = st.chat ?: return@update st
                            st.copy(
                                chat = cur.copy(
                                    threadId = firstOutcome.threadId ?: cur.threadId,
                                    address = first.recipient,
                                    contactName = cur.contactName ?: first.name,
                                    isNew = false,
                                    draft = "",
                                    sending = false,
                                ),
                            )
                        }
                        refreshChat(showLoading = false)
                        loadConversations(showLoading = false)
                    } else {
                        val local = localForSingle
                        _state.update { st ->
                            val cur = st.chat ?: return@update st
                            st.copy(
                                chat = cur.copy(
                                    threadId = firstOutcome.threadId ?: cur.threadId,
                                    address = first.recipient,
                                    contactName = cur.contactName ?: first.name,
                                    isNew = false,
                                    draft = "",
                                    sending = false,
                                    messages = if (local != null) SentOverlay.mergeMessages(cur.messages, listOf(local)) else cur.messages,
                                ),
                            ).withDisplayed()
                        }
                    }
                } else {
                    _state.update { st ->
                        st.copy(
                            chat = ChatUiState(
                                threadId = firstOutcome.threadId,
                                address = first.recipient,
                                contactName = first.name,
                                isNew = false,
                                loading = true,
                                draft = "",
                            ),
                        )
                    }
                    refreshChat(showLoading = false)
                    loadConversations(showLoading = false)
                }

                val parts = firstOutcome.parts
                val suffix = if (!multi && parts > 1) "，分 $parts 条发送" else ""
                val text = when {
                    bad.isNotEmpty() -> {
                        val reason = errorMessage(bad.first().error ?: Exception(), "发送失败，请稍后重试")
                        "已发送 ${ok.size} 个，${bad.size} 个失败：$reason"
                    }
                    multi -> "已向 ${ok.size} 个收件人发送短信"
                    firstOutcome.persisted -> "短信已发送$suffix"
                    else -> "短信已发送$suffix（未写入系统短信，设为默认短信应用后可保存记录）"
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

    /** 把当前会话输入框内容加入定时发送队列，由 AlarmManager 到点触发。 */
    fun scheduleCurrentDraft(scheduledAt: Long) {
        val chat = _state.value.chat ?: return
        if (chat.sending) return
        val address = chat.address.trim()
        val body = chat.draft.trim()
        val now = System.currentTimeMillis()
        val pending = scheduledStore.load()
        val error = ScheduledSendRules.validate(
            address = address,
            body = body,
            scheduledAt = scheduledAt,
            now = now,
            pendingCount = ScheduledSendRules.upcoming(pending, now).size,
        )
        if (error != null) {
            _events.tryEmit(MessagesEvent.Message(error))
            return
        }
        val message = ScheduledMessage(
            id = UUID.randomUUID().toString(),
            address = address,
            body = body,
            scheduledAt = scheduledAt,
            subscriptionId = selectedSubscription(),
        )
        val updated = pending + message
        scheduledStore.save(updated)
        ScheduledSendScheduler.schedule(appContext, message)
        _state.update { it.copy(scheduledMessages = ScheduledSendRules.upcoming(updated, now)) }
        onDraftChange("")
        val label = MessageTime.fullLabel(scheduledAt, ZoneId.systemDefault())
        _events.tryEmit(MessagesEvent.Message("已定时发送：$label"))
    }

    /** 取消一条尚未发送的定时短信并撤销闹钟。 */
    fun cancelScheduledMessage(id: String) {
        val updated = scheduledStore.load().filterNot { it.id == id }
        scheduledStore.save(updated)
        ScheduledSendScheduler.cancel(appContext, id)
        _state.update {
            it.copy(scheduledMessages = ScheduledSendRules.upcoming(updated, System.currentTimeMillis()))
        }
        _events.tryEmit(MessagesEvent.Message("已取消定时短信"))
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

    // ---------- 归档与多选 ----------

    fun openArchive() {
        _state.update {
            it.copy(
                viewingArchived = true,
                viewingFavorites = false,
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
                query = "",
                searchHits = emptyList(),
                searchingMessages = false,
                searchHasMore = false,
                loadingMoreSearch = false,
            )
        }
    }

    fun closeArchive() {
        _state.update {
            it.copy(
                viewingArchived = false,
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
            )
        }
    }

    // ---------- 收藏短信 ----------

    fun openFavorites() {
        _state.update {
            it.copy(
                viewingFavorites = true,
                viewingArchived = false,
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
                query = "",
                searchHits = emptyList(),
                searchingMessages = false,
                searchHasMore = false,
                loadingMoreSearch = false,
            )
        }
    }

    fun closeFavorites() {
        _state.update {
            it.copy(
                viewingFavorites = false,
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
            )
        }
    }

    fun isFavorite(message: SmsMessage): Boolean = FavoriteMessages.contains(_state.value.favorites, message)

    /** 收藏 / 取消收藏单条短信，保存在应用私有存储中。 */
    fun toggleFavorite(message: SmsMessage) {
        val removing = isFavorite(message)
        val updated = FavoriteMessages.toggle(_state.value.favorites, message)
        favorites.clear()
        favorites.addAll(updated)
        prefs.edit().putString(KEY_FAVORITES, FavoriteMessagesCodec.encode(updated)).apply()
        _state.update { it.copy(actionSheet = null, favorites = updated) }
        _events.tryEmit(MessagesEvent.Message(if (removing) "已取消收藏" else "已收藏短信"))
    }

    fun removeFavorite(favorite: FavoriteMessage) {
        val current = _state.value.favorites
        val updated = FavoriteMessages.remove(current, favorite)
        if (updated.size == current.size) return
        favorites.clear()
        favorites.addAll(updated)
        prefs.edit().putString(KEY_FAVORITES, FavoriteMessagesCodec.encode(updated)).apply()
        _state.update { it.copy(favorites = updated) }
        _events.tryEmit(MessagesEvent.Message("已取消收藏"))
    }

    fun openFavorite(favorite: FavoriteMessage) {
        val key = SentOverlay.addressKey(favorite.address)
        val contactName = (_state.value.conversations + _state.value.archivedConversations)
            .firstOrNull { SentOverlay.addressKey(it.address) == key }
            ?.contactName
        openConversation(
            ConversationSummary(
                threadId = favorite.threadId,
                address = favorite.address,
                contactName = contactName,
                snippet = ConversationDisplay.snippet(favorite.body),
                date = favorite.date,
                lastDirection = favorite.direction,
            ),
        )
    }

    private fun persistArchived(keys: Set<String>) {
        archivedKeys.clear()
        archivedKeys.addAll(keys)
        prefs.edit().putStringSet(KEY_ARCHIVED, HashSet(archivedKeys)).apply()
    }

    fun isArchived(address: String): Boolean = ConversationSelection.keyOf(address) in archivedKeys

    fun toggleArchive(conversation: ConversationSummary) {
        val key = ConversationSelection.keyOf(conversation.address)
        if (key.isEmpty()) return
        val archiving = key !in archivedKeys
        val updated = if (archiving) archivedKeys + key else archivedKeys - key
        persistArchived(updated)
        _state.update {
            it.copy(
                actionSheet = null,
                selectionMode = false,
                selectedConversationKeys = emptySet(),
            ).withDisplayed()
        }
        _events.tryEmit(MessagesEvent.Message(if (archiving) "已归档会话" else "已取消归档"))
    }

    fun startSelection(conversation: ConversationSummary) {
        val key = ConversationSelection.keyOf(conversation.address)
        if (key.isEmpty()) return
        _state.update {
            it.copy(
                actionSheet = null,
                selectionMode = true,
                selectedConversationKeys = setOf(key),
                viewingArchived = key in archivedKeys,
            )
        }
    }

    fun toggleSelection(conversation: ConversationSummary) {
        val key = ConversationSelection.keyOf(conversation.address)
        if (key.isEmpty()) return
        _state.update {
            it.copy(selectedConversationKeys = ConversationSelection.toggle(it.selectedConversationKeys, key))
        }
    }

    fun toggleSelectAll() {
        val st = _state.value
        val list = when {
            st.viewingArchived -> st.archivedConversations
            st.settings.splitTabs && st.listTab == ListTab.NOTIFICATIONS -> st.notificationGroups.map { it.latest }
            st.settings.splitTabs && st.listTab == ListTab.MESSAGES -> st.messageConversations
            else -> st.conversations
        }
        val keys = ConversationSelection.keysOf(list)
        _state.update {
            it.copy(selectedConversationKeys = ConversationSelection.toggleAll(it.selectedConversationKeys, keys))
        }
    }

    fun cancelSelection() {
        _state.update { it.copy(selectionMode = false, selectedConversationKeys = emptySet()) }
    }

    private fun selectedConversations(state: MessagesUiState): List<ConversationSummary> {
        if (state.selectedConversationKeys.isEmpty()) return emptyList()
        return (state.conversations + state.archivedConversations).filter {
            ConversationSelection.keyOf(it.address) in state.selectedConversationKeys
        }
    }

    fun archiveSelected() {
        val st = _state.value
        val selected = selectedConversations(st)
        if (selected.isEmpty()) return
        val keys = selected.map { ConversationSelection.keyOf(it.address) }.filter { it.isNotEmpty() }.toSet()
        val unarchive = st.viewingArchived
        val updated = if (unarchive) archivedKeys - keys else archivedKeys + keys
        persistArchived(updated)
        _state.update {
            it.copy(
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
            ).withDisplayed()
        }
        _events.tryEmit(
            MessagesEvent.Message(
                if (unarchive) "已取消归档 ${selected.size} 个会话" else "已归档 ${selected.size} 个会话",
            ),
        )
    }

    fun markSelectedRead() {
        val selected = selectedConversations(_state.value)
        if (selected.isEmpty()) return
        selected.forEach { readCleared += SentOverlay.addressKey(it.address) }
        _state.update {
            it.copy(
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
            ).withDisplayed()
        }
        viewModelScope.launch {
            io { selected.forEach { repository.markConversationRead(it.threadId, it.address) } }
        }
        _events.tryEmit(MessagesEvent.Message("已标记 ${selected.size} 个会话为已读"))
    }

    fun toggleSelectedCategory() {
        val st = _state.value
        val selected = selectedConversations(st)
        if (selected.isEmpty()) return
        val overrides = st.categoryOverrides
        val allNotifications = selected.all { conversation ->
            overrides.categoryFor(
                conversation.address,
                conversation.snippet,
                conversation.contactName,
                conversation.latestMessageId,
            ) == MessageCategory.NOTIFICATION
        }
        val target = if (allNotifications) MessageCategory.MESSAGE else MessageCategory.NOTIFICATION
        var updated = overrides
        selected.forEach { updated = updated.withConversation(it.address, target) }
        applyOverrides(updated)
        _state.update {
            it.copy(
                selectionMode = false,
                selectedConversationKeys = emptySet(),
                actionSheet = null,
            ).withDisplayed()
        }
        _events.tryEmit(MessagesEvent.Message(if (target == MessageCategory.NOTIFICATION) "已标为通知" else "已标为消息"))
    }

    fun requestDeleteSelected() {
        val selected = selectedConversations(_state.value)
        if (selected.isEmpty()) return
        _state.update {
            it.copy(
                actionSheet = null,
                confirm = ConfirmDialogState(
                    action = ConfirmAction.DELETE_CONVERSATIONS,
                    title = "删除所选 ${selected.size} 个会话？",
                    description = "将删除所选会话的全部短信并移入最近删除，30 天内可恢复。",
                    confirmLabel = "删除",
                    destructive = true,
                ),
            )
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

    /** 通知页顶部验证码卡片：点按复制最新验证码。 */
    fun copyOtpCode(entry: OtpCodeEntry) {
        val clipboard = appContext.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            _events.tryEmit(MessagesEvent.Message("无法访问剪贴板"))
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("验证码", entry.code))
        _events.tryEmit(MessagesEvent.Message("已复制验证码 ${entry.code}"))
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

    /** 长按陌生号码：打开系统联系人编辑页面并预填号码。 */
    fun requestSaveContact() {
        val target = _state.value.actionSheet ?: return
        val address: String
        val contactName: String?
        when (target) {
            is LongPressTarget.Conversation -> {
                address = target.conversation.address
                contactName = target.conversation.contactName
            }
            is LongPressTarget.MessageItem -> {
                address = target.message.address
                val chat = _state.value.chat
                contactName = chat
                    ?.takeIf { !it.isNew && SentOverlay.addressKey(it.address) == SentOverlay.addressKey(address) }
                    ?.contactName
            }
        }
        _state.update { it.copy(actionSheet = null) }
        if (!ContactActions.canSaveToContacts(address, contactName)) {
            _events.tryEmit(MessagesEvent.Message("该号码无需保存到联系人"))
            return
        }
        _events.tryEmit(MessagesEvent.SaveToContacts(address.trim()))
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
                            description = "将删除与「$title」的全部短信并移入最近删除，30 天内可恢复。",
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
                        description = "删除后将移入最近删除，30 天内可恢复。",
                        confirmLabel = "删除",
                        destructive = true,
                        message = target.message,
                    ),
                )
            }
        }
    }

    /** 左滑删除：直接移入最近删除（不弹确认，可在最近删除中恢复）。 */
    fun swipeDeleteConversation(conversation: ConversationSummary) {
        deleteConversation(conversation)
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
            ConfirmAction.DELETE_CONVERSATIONS -> deleteSelectedConversations()
            ConfirmAction.DELETE_MESSAGE -> dialog.message?.let(::deleteMessage)
            ConfirmAction.CLEAR_TRASH -> clearTrash()
        }
    }

    private fun deleteConversation(conversation: ConversationSummary) {
        deleteConversations(listOf(conversation))
    }

    private fun deleteSelectedConversations() {
        val selected = selectedConversations(_state.value)
        if (selected.isEmpty()) {
            _state.update { it.copy(confirm = null, selectionMode = false, selectedConversationKeys = emptySet()) }
            return
        }
        deleteConversations(selected)
    }

    private fun deleteConversations(conversations: List<ConversationSummary>) {
        _state.update { it.copy(confirm = null, selectionMode = false, selectedConversationKeys = emptySet()) }
        if (conversations.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val entries = ArrayList<DeletedSms>()
            var deleted = 0
            var failed = 0
            var lastError: Throwable? = null
            var archiveChanged = false
            for (conversation in conversations) {
                val key = SentOverlay.addressKey(conversation.address)
                val local = localSent[key]?.toList().orEmpty()
                val result = io {
                    val sys = repository.loadMessages(conversation.threadId, conversation.address)
                    repository.deleteConversation(conversation.threadId, conversation.address)
                    sys
                }
                result.onSuccess { sys ->
                    localSent.remove(key)
                    overlayNames.remove(key)
                    if (archivedKeys.remove(ConversationSelection.keyOf(conversation.address))) archiveChanged = true
                    sys.forEach { m ->
                        entries += DeletedSms(
                            id = m.id,
                            address = m.address.ifEmpty { conversation.address },
                            contactName = conversation.contactName,
                            body = m.body,
                            date = m.date,
                            direction = m.direction,
                            read = m.read,
                            deletedAt = now,
                            localOnly = false,
                        )
                    }
                    local.forEach { m ->
                        entries += DeletedSms(
                            id = m.id,
                            address = m.address,
                            contactName = conversation.contactName,
                            body = m.body,
                            date = m.date,
                            direction = m.direction,
                            read = m.read,
                            deletedAt = now,
                            localOnly = true,
                        )
                    }
                    deleted++
                }.onFailure { e ->
                    if (local.isNotEmpty() && e is MessageWriteException && e.message?.startsWith("未找到") == true) {
                        // 该会话只存在于本地叠加层，没有系统短信可删，直接清理本地即可。
                        localSent.remove(key)
                        overlayNames.remove(key)
                        if (archivedKeys.remove(ConversationSelection.keyOf(conversation.address))) archiveChanged = true
                        local.forEach { m ->
                            entries += DeletedSms(
                                id = m.id,
                                address = m.address,
                                contactName = conversation.contactName,
                                body = m.body,
                                date = m.date,
                                direction = m.direction,
                                read = m.read,
                                deletedAt = now,
                                localOnly = true,
                            )
                        }
                        deleted++
                    } else {
                        failed++
                        lastError = e
                    }
                }
            }
            persistLocalOverlay()
            if (archiveChanged) {
                prefs.edit().putStringSet(KEY_ARCHIVED, HashSet(archivedKeys)).apply()
            }
            if (entries.isNotEmpty()) addToTrash(entries)
            _state.update { it.withDisplayed() }
            loadConversations(showLoading = false)
            if (_state.value.query.isNotBlank()) restartSearchIfActive()
            val error = lastError
            val text = when {
                deleted == 0 && error != null -> errorMessage(error, "删除失败，请稍后重试")
                conversations.size == 1 -> "已删除会话，可在最近删除中恢复"
                failed > 0 -> "已删除 $deleted 个会话，$failed 个失败"
                else -> "已删除 $deleted 个会话，可在最近删除中恢复"
            }
            _events.tryEmit(MessagesEvent.Message(text))
        }
    }

    private fun deleteMessage(message: SmsMessage) {
        _state.update { it.copy(confirm = null) }
        val key = SentOverlay.addressKey(message.address)
        val chatName = _state.value.chat
            ?.takeIf { SentOverlay.addressKey(it.address) == key }
            ?.contactName
        val now = System.currentTimeMillis()
        val entry = DeletedSms(
            id = message.id,
            address = message.address,
            contactName = chatName,
            body = message.body,
            date = message.date,
            direction = message.direction,
            read = message.read,
            deletedAt = now,
            localOnly = message.id < 0,
        )
        if (message.id < 0) {
            localSent[key]?.removeAll { it.id == message.id }
            if (localSent[key]?.isEmpty() == true) localSent.remove(key)
            persistLocalOverlay()
            addToTrash(listOf(entry))
            _state.update { st ->
                val chat = st.chat
                val updatedChat = if (chat != null && SentOverlay.addressKey(chat.address) == key) {
                    chat.copy(messages = chat.messages.filterNot { it.id == message.id })
                } else {
                    chat
                }
                st.copy(chat = updatedChat).withDisplayed()
            }
            _events.tryEmit(MessagesEvent.Message("已删除短信，可在最近删除中恢复"))
            return
        }
        viewModelScope.launch {
            val result = io { repository.deleteMessage(message.id) }
            result.onSuccess {
                addToTrash(listOf(entry))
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
                _events.tryEmit(MessagesEvent.Message("已删除短信，可在最近删除中恢复"))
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
        private const val KEY_ARCHIVED = "archived_keys"
        private const val KEY_FAVORITES = "favorite_messages"
        private const val KEY_LOCAL_SENT = "local_sent_overlay"
        private const val KEY_SIM = "selected_subscription_id"
        private const val KEY_DRAFT_PREFIX = "draft_"
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val CONTACTS_REFRESH_DEBOUNCE_MS = 350L
        private const val SEARCH_LIMIT = 50
        private const val RECENT_RECIPIENT_LIMIT = 5
        private const val CALL_LOG_LIMIT = 200
        private const val MAX_TRASH = 500
        private val BACKUP_NAME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

        fun factory(repository: MessagesRepository, appContext: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MessagesViewModel(repository, appContext.applicationContext)
            }
        }
    }
}
