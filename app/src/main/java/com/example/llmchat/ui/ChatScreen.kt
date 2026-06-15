package com.example.llmchat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.llmchat.data.ChatMessage
import dev.jeziellago.compose.markdowntext.MarkdownText
import kotlinx.coroutines.launch

private val SyncGreen = Color(0xFF2E7D32)

@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChatDrawer(
                sessions = state.sessions,
                activeId = state.activeSessionId,
                onNewChat = {
                    viewModel.newChat()
                    scope.launch { drawerState.close() }
                },
                onSelect = {
                    viewModel.selectChat(it)
                    scope.launch { drawerState.close() }
                },
                onDelete = viewModel::deleteChat,
            )
        },
    ) {
        ChatScaffold(
            state = state,
            viewModel = viewModel,
            onOpenDrawer = { scope.launch { drawerState.open() } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScaffold(
    state: ChatUiState,
    viewModel: ChatViewModel,
    onOpenDrawer: () -> Unit,
) {
    var showSettings by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val messages = state.activeSession?.messages.orEmpty()

    // Auto-scroll to the newest content as messages are added or grow, and when
    // switching to a different session.
    LaunchedEffect(state.activeSessionId, messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    // Surface unreachable-server errors from the Sync action as a Snackbar.
    LaunchedEffect(state.syncStatus) {
        (state.syncStatus as? SyncStatus.Error)?.let {
            snackbarHostState.showSnackbar("Cannot reach server: ${it.message}")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The top bar handles the status-bar inset itself; the input bar owns the
        // bottom (nav + IME) insets. Zeroing content insets here avoids the bottom
        // inset being applied twice, which is what pushed the bar up the screen.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Filled.Menu, contentDescription = "Open chats")
                    }
                },
                title = {
                    Column {
                        Text("LLMchat")
                        ModelSelector(
                            current = state.config.model,
                            models = state.availableModels,
                            onSelect = viewModel::selectModel,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleTheme() }) {
                        if (state.darkTheme) {
                            Icon(Icons.Filled.LightMode, contentDescription = "Switch to light mode")
                        } else {
                            Icon(Icons.Filled.DarkMode, contentDescription = "Switch to dark mode")
                        }
                    }
                    IconButton(onClick = { viewModel.clearActiveChat() }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear chat")
                    }
                    IconButton(onClick = {
                        viewModel.resetSyncStatus()
                        showSettings = true
                    }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message, darkTheme = state.darkTheme)
                }
            }

            InputBar(
                isStreaming = state.isActiveStreaming,
                onSend = viewModel::sendMessage,
                onStop = viewModel::stopStreaming,
            )
        }
    }

    if (showSettings) {
        SettingsDialog(
            baseUrl = state.config.baseUrl,
            syncStatus = state.syncStatus,
            onSync = viewModel::syncBaseUrl,
            onUrlEdited = viewModel::resetSyncStatus,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun ModelSelector(
    current: String,
    models: List<String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // Without a reachable server there are no models — the selector is disabled and
    // shows a muted "Disconnected" placeholder instead of a stale model name.
    val enabled = models.isNotEmpty()

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.clickable { expanded = true } else Modifier)
            .padding(vertical = 2.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when {
                !enabled -> "No models available"
                current.isBlank() -> "Select model"
                else -> current
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            },
        )
        if (enabled) {
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Change model",
                tint = MaterialTheme.colorScheme.secondary,
            )

            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                models.forEach { model ->
                    DropdownMenuItem(
                        text = { Text(model) },
                        onClick = {
                            onSelect(model)
                            expanded = false
                        },
                        trailingIcon = {
                            if (model == current) {
                                Icon(Icons.Filled.Check, contentDescription = "Selected")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatDrawer(
    sessions: List<ChatSession>,
    activeId: Long,
    onNewChat: () -> Unit,
    onSelect: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    ModalDrawerSheet(
        // Slimmer than the Material default so the active chat stays visible behind it.
        modifier = Modifier.width(264.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Chats",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
        )

        NavigationDrawerItem(
            label = { Text("New chat") },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            selected = false,
            onClick = onNewChat,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn {
            items(sessions, key = { it.id }) { session ->
                NavigationDrawerItem(
                    label = {
                        Text(
                            text = session.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    selected = session.id == activeId,
                    onClick = { onSelect(session.id) },
                    badge = {
                        IconButton(onClick = { onDelete(session.id) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Delete chat")
                        }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                )
            }
        }
    }
}

// ---- Message rendering ----------------------------------------------------

@Composable
private fun MessageBubble(message: ChatMessage, darkTheme: Boolean) {
    val isUser = message.isUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (isUser) {
            Bubble(content = message.content, isUser = true, darkTheme = darkTheme)
            return@Row
        }

        // Assistant: optional reasoning block + answer, or a loading indicator
        // while we wait for the very first token.
        Column(
            modifier = Modifier.widthIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (message.content.isEmpty() && message.isStreaming) {
                ThinkingIndicator()
            } else {
                val parsed = remember(message.content) { parseReply(message.content) }
                parsed.reasoning?.let { reasoning ->
                    ThinkingBlock(
                        reasoning = reasoning,
                        inProgress = parsed.thinkOpen && message.isStreaming,
                    )
                }
                // Drop the leading whitespace/newlines a model often leaves after
                // </think>, and don't render a bubble for a blank answer.
                val answerText = if (parsed.reasoning != null) parsed.answer.trim() else parsed.answer
                if (answerText.isNotBlank()) {
                    Bubble(
                        content = answerText,
                        isUser = false,
                        streaming = message.isStreaming && !parsed.thinkOpen,
                        darkTheme = darkTheme,
                    )
                }
            }
        }
    }
}

@Composable
private fun Bubble(content: String, isUser: Boolean, darkTheme: Boolean, streaming: Boolean = false) {
    // Soft tonal surfaces — a gentle indigo tint for the user, neutral for the
    // assistant — instead of a saturated accent fill.
    Surface(
        color = if (isUser) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isUser) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = RoundedCornerShape(
            topStart = 22.dp,
            topEnd = 22.dp,
            bottomEnd = if (isUser) 6.dp else 22.dp,
            bottomStart = if (isUser) 22.dp else 6.dp,
        ),
        modifier = Modifier.widthIn(max = 300.dp),
    ) {
        val display = if (streaming) "$content ▍" else content
        val padding = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)

        if (isUser) {
            // User text is plain; render it verbatim.
            Text(
                text = display,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Start,
                modifier = padding,
            )
        } else {
            // Assistant replies are Markdown. The text color is carried in the
            // TextStyle (from the bubble's contentColor) and is updated live, while
            // code-block/link colors are baked by Markwon when it renders — so we
            // feed those discrete per-theme values and re-create the view on a theme
            // flip via key(darkTheme). Markwon renders partial syntax (unclosed **,
            // ```) gracefully while streaming.
            val codeBackground = if (darkTheme) Color(0xFF0E0F12) else Color(0xFFE9EAF0)
            val codeText = if (darkTheme) Color(0xFFE4E2E6) else Color(0xFF1A1B1E)
            val linkColor = if (darkTheme) Color(0xFFB4BBFF) else Color(0xFF4F5BD5)
            key(darkTheme) {
                MarkdownText(
                    markdown = display,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = LocalContentColor.current,
                    ),
                    linkColor = linkColor,
                    syntaxHighlightColor = codeBackground,
                    syntaxHighlightTextColor = codeText,
                    modifier = padding,
                )
            }
        }
    }
}

/** "Model is thinking…" bubble shown before the first token arrives. */
@Composable
private fun ThinkingIndicator() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PulsingDots()
            Text(
                text = "Model is thinking…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Collapsible, grayed-out italic box for the model's `<think>` reasoning. */
@Composable
private fun ThinkingBlock(reasoning: String, inProgress: Boolean) {
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
            )
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (inProgress) "Reasoning…" else "Reasoning",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            if (inProgress) {
                PulsingDots(dotSize = 5.dp)
                Spacer(Modifier.width(2.dp))
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse reasoning" else "Expand reasoning",
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = reasoning.trim(),
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun PulsingDots(dotSize: androidx.compose.ui.unit.Dp = 8.dp) {
    val transition = rememberInfiniteTransition(label = "thinking")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = index * 150, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$index",
            )
            Box(
                Modifier
                    .size(dotSize)
                    .alpha(alpha)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
            )
        }
    }
}

/** Split a streamed reply into reasoning (`<think>…</think>`) and the answer. */
private data class ParsedReply(
    val reasoning: String?,
    val answer: String,
    val thinkOpen: Boolean,
)

private fun parseReply(content: String): ParsedReply {
    val open = "<think>"
    val close = "</think>"
    val start = content.indexOf(open)
    if (start < 0) return ParsedReply(reasoning = null, answer = content, thinkOpen = false)

    val afterOpen = start + open.length
    val before = content.substring(0, start)
    val end = content.indexOf(close, afterOpen)
    return if (end < 0) {
        // Closing tag not streamed yet — still reasoning.
        ParsedReply(reasoning = content.substring(afterOpen), answer = before, thinkOpen = true)
    } else {
        val after = content.substring(end + close.length)
        ParsedReply(reasoning = content.substring(afterOpen, end), answer = before + after, thinkOpen = false)
    }
}

// ---- Input + settings -----------------------------------------------------

@Composable
private fun InputBar(
    isStreaming: Boolean,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
) {
    var text by remember { mutableStateOf("") }

    fun submit() {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            onSend(trimmed)
            text = ""
        }
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Pad by whichever is taller: the nav bar (keyboard closed) or the
                // IME (keyboard open). union() takes the per-side max, so the bar sits
                // flush above the keyboard with no extra gap, and the chat list above
                // shrinks to fit.
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                // Disabled while a response streams; the Stop button takes over.
                enabled = !isStreaming,
                placeholder = { Text(if (isStreaming) "Generating…" else "Message…") },
                maxLines = 5,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.outline,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
            )

            FilledIconButton(
                onClick = { if (isStreaming) onStop() else submit() },
                enabled = isStreaming || text.isNotBlank(),
            ) {
                if (isStreaming) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop")
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    baseUrl: String,
    syncStatus: SyncStatus,
    onSync: (String) -> Unit,
    onUrlEdited: () -> Unit,
    onDismiss: () -> Unit,
) {
    var urlField by remember { mutableStateOf(baseUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                // --- Server ------------------------------------------------
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Server")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = urlField,
                            onValueChange = {
                                urlField = it
                                onUrlEdited()
                            },
                            label = { Text("Base URL") },
                            placeholder = { Text("http://host:11434") },
                            singleLine = true,
                            isError = syncStatus is SyncStatus.Error,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        )
                        SyncButton(status = syncStatus, onClick = { onSync(urlField) })
                    }
                    when (syncStatus) {
                        is SyncStatus.Success -> Text(
                            text = "Connected — ${syncStatus.modelCount} models found.",
                            style = MaterialTheme.typography.labelMedium,
                            color = SyncGreen,
                        )
                        is SyncStatus.Error -> Text(
                            text = syncStatus.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        else -> Text(
                            text = "Sync to test the connection and load models.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SyncButton(status: SyncStatus, onClick: () -> Unit) {
    val colors = if (status is SyncStatus.Success) {
        IconButtonDefaults.filledIconButtonColors(
            containerColor = SyncGreen,
            contentColor = Color.White,
        )
    } else {
        IconButtonDefaults.filledIconButtonColors()
    }

    FilledIconButton(
        onClick = onClick,
        enabled = status != SyncStatus.Syncing,
        colors = colors,
    ) {
        when (status) {
            SyncStatus.Syncing -> CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            is SyncStatus.Success -> Icon(Icons.Filled.Check, contentDescription = "Synced")
            else -> Icon(Icons.Filled.Sync, contentDescription = "Sync server")
        }
    }
}
