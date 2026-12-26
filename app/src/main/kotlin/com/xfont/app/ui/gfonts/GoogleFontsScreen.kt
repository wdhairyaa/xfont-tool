package com.xfont.app.ui.gfonts

import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xfont.app.manager.FontFileManager
import com.xfont.app.manager.GoogleFontFamily
import com.xfont.app.manager.GoogleFontsManager
import com.xfont.app.ui.theme.ExpressiveIconShapes
import com.xfont.app.ui.theme.XFontTypography
import com.xfont.app.ui.theme.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleFontsScreen(
    fileManager: FontFileManager,
    isActive: Boolean = false,
    searchFocusTrigger: Int = 0,
    onResetSearchFocusTrigger: () -> Unit = {},
    onFontDownloaded: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    var catalog by remember { mutableStateOf<List<GoogleFontFamily>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }

    var downloadedFamilies by remember {
        mutableStateOf(GoogleFontsManager.getDownloadedFamilies(fileManager))
    }
    val downloadingProgress = remember { mutableStateMapOf<String, Float>() }
    var previewFontTarget by remember { mutableStateOf<GoogleFontFamily?>(null) }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(searchFocusTrigger) {
        if (searchFocusTrigger > 0) {
            searchFocusRequester.requestFocus()
            onResetSearchFocusTrigger()
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    fun loadCatalog(forceRefresh: Boolean = false) {
        isLoading = true
        loadError = false
        scope.launch {
            val result = GoogleFontsManager.fetchCatalog(forceRefresh = forceRefresh)
            catalog = result
            loadError = result.isEmpty()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadCatalog(forceRefresh = false)
    }

    // Re-sync downloaded ticks whenever user switches back to this tab
    LaunchedEffect(isActive) {
        if (isActive) {
            val synced = withContext(Dispatchers.IO) {
                GoogleFontsManager.getDownloadedFamilies(fileManager)
            }
            downloadedFamilies = synced
        }
    }

    BackHandler(enabled = isActive && (isSearchFocused || searchQuery.isNotEmpty())) {
        focusManager.clearFocus()
        searchQuery = ""
    }

    val categories = remember {
        listOf("All", "Variable", "Sans Serif", "Serif", "Display", "Handwriting", "Monospace")
    }

    val filteredFonts by remember(catalog, searchQuery, selectedCategory) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            catalog.filter { item ->
                val matchesQuery = q.isEmpty() || item.family.lowercase().contains(q)
                val matchesCategory = when (selectedCategory) {
                    "All" -> true
                    "Variable" -> item.isVariable
                    else -> item.category.equals(selectedCategory, ignoreCase = true)
                }
                matchesQuery && matchesCategory
            }
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusManager.clearFocus()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Google Fonts",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = XFontTypography.title800,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (catalog.isNotEmpty()) {
                        Text(
                            text = "${filteredFonts.size} fonts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = XFontTypography.body400,
                        fontWeight = FontWeight.Normal
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .focusRequester(searchFocusRequester)
                        .onFocusChanged { isSearchFocused = it.isFocused },
                    placeholder = {
                        Text(
                            text = "Search Google Fonts...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = XFontTypography.body400,
                            fontWeight = FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty() || isSearchFocused) {
                            IconButton(onClick = {
                                searchQuery = ""
                                focusManager.clearFocus()
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(categories) { category ->
                        FilterChip(
                            modifier = Modifier.pressScale(0.95f),
                            selected = selectedCategory == category,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategory = category
                                scope.launch { listState.scrollToItem(0) }
                            },
                            label = {
                                Text(
                                    text = category,
                                    fontFamily = XFontTypography.body400,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = isLoading && catalog.isNotEmpty(),
            onRefresh = {
                loadCatalog(forceRefresh = true)
                downloadedFamilies = GoogleFontsManager.getDownloadedFamilies(fileManager)
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            if (isLoading && catalog.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Loading Google Fonts catalog...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (loadError && catalog.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Unable to load Google Fonts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Check your internet connection and try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { loadCatalog(forceRefresh = true) },
                        modifier = Modifier.pressScale(0.96f)
                    ) {
                        Text("Retry")
                    }
                }
            } else if (filteredFonts.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No fonts matching \"$searchQuery\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredFonts, key = { it.family }) { font ->
                        val safeName = remember(font.family) { GoogleFontsManager.sanitizeFolderName(font.family) }
                        val isDownloaded = safeName in downloadedFamilies
                        val downloadProgress = downloadingProgress[font.family]
                        val isDownloading = downloadProgress != null

                        var previewFontFamily by remember(font.family) {
                            mutableStateOf(GoogleFontsManager.getCachedPreviewFontFamily(font.family))
                        }

                        LaunchedEffect(font.family) {
                            if (previewFontFamily == null) {
                                val loaded = GoogleFontsManager.loadPreviewFontFamily(context, font.family)
                                if (loaded != null) {
                                    previewFontFamily = loaded
                                }
                            }
                        }

                        val expressiveShape = remember(font.family) {
                            ExpressiveIconShapes.shapeFor(font.family, 1)
                        }
                        val shapeBgColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)

                        Card(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                focusManager.clearFocus()
                                previewFontTarget = font
                            },
                            modifier = Modifier
                                .pressScale(0.98f)
                                .fillMaxWidth()
                                .height(72.dp),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 16.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .drawWithCache {
                                            val outline = expressiveShape.createOutline(size, layoutDirection, this)
                                            onDrawBehind {
                                                when (outline) {
                                                    is Outline.Generic -> drawPath(outline.path, color = shapeBgColor)
                                                    is Outline.Rounded -> drawOutline(outline, color = shapeBgColor)
                                                    is Outline.Rectangle -> drawOutline(outline, color = shapeBgColor)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "T",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = previewFontFamily ?: FontFamily.SansSerif
                                        ),
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = font.family,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontFamily = previewFontFamily ?: FontFamily.Default,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    val meta = buildString {
                                        if (font.isVariable) append("Variable • ")
                                        append("${font.styleCount} ${if (font.styleCount == 1) "style" else "styles"} • ${font.category}")
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (font.isVariable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                val actionState = when {
                                    isDownloading -> 1
                                    isDownloaded -> 2
                                    else -> 0
                                }

                                AnimatedContent(
                                    targetState = actionState,
                                    transitionSpec = {
                                        (scaleIn(initialScale = 0.7f) + fadeIn()) togetherWith
                                                (scaleOut(targetScale = 0.7f) + fadeOut())
                                    },
                                    label = "downloadState"
                                ) { state ->
                                    when (state) {
                                        1 -> {
                                            Box(
                                                modifier = Modifier.size(44.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    progress = { (downloadProgress ?: 0f).coerceIn(0.08f, 1f) },
                                                    modifier = Modifier.size(26.dp),
                                                    strokeWidth = 3.dp
                                                )
                                            }
                                        }
                                        2 -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                                    .clickable {
                                                        Toast.makeText(
                                                            context,
                                                            "Saved in Fonts/GFonts/$safeName",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Downloaded",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        else -> {
                                            IconButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    downloadingProgress[font.family] = 0.05f
                                                    scope.launch {
                                                        val ok = GoogleFontsManager.downloadFamily(
                                                            context = context,
                                                            fileManager = fileManager,
                                                            family = font.family,
                                                            onProgress = { progress ->
                                                                downloadingProgress[font.family] = progress
                                                            }
                                                        )
                                                        downloadingProgress.remove(font.family)
                                                        if (ok) {
                                                            downloadedFamilies = downloadedFamilies + safeName
                                                            onFontDownloaded()
                                                            Toast.makeText(
                                                                context,
                                                                "Downloaded ${font.family} to GFonts",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        } else {
                                                            Toast.makeText(
                                                                context,
                                                                "Failed to download ${font.family}",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.pressScale(0.9f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Download,
                                                    contentDescription = "Download ${font.family}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Floating Font Preview Popup (matches FontPreviewScreen card without any buttons)
    val targetPreview = previewFontTarget
    if (targetPreview != null) {
        var fullPreviewFontFamily by remember(targetPreview.family) { mutableStateOf<FontFamily?>(null) }
        var isPreviewLoading by remember(targetPreview.family) { mutableStateOf(true) }
        var previewLoadFailed by remember(targetPreview.family) { mutableStateOf(false) }

        val defaultPreviewSentence = "The quick brown fox jumps over the lazy dog."
        var customPreviewText by remember(targetPreview.family) { mutableStateOf(defaultPreviewSentence) }

        LaunchedEffect(targetPreview.family) {
            isPreviewLoading = true
            previewLoadFailed = false
            val file = GoogleFontsManager.fetchOrLoadFullPreviewFont(
                context = context,
                fileManager = fileManager,
                family = targetPreview.family
            )
            if (file != null) {
                val loadedFamily = withContext(Dispatchers.IO) {
                    try {
                        Typeface.createFromFile(file)?.let { FontFamily(it) }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (loadedFamily != null) {
                    fullPreviewFontFamily = loadedFamily
                } else {
                    previewLoadFailed = true
                }
            } else {
                previewLoadFailed = true
            }
            isPreviewLoading = false
        }

        Dialog(
            onDismissRequest = { previewFontTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                if (isPreviewLoading) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Loading ${targetPreview.family} preview...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (previewLoadFailed || fullPreviewFontFamily == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = "Unable to load ${targetPreview.family} preview",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val activeFontFamily = fullPreviewFontFamily!!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sentence Case (Editable)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = XFontTypography.previewLabel300,
                                fontWeight = FontWeight.Light,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = targetPreview.family,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = XFontTypography.previewLabel300,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        BasicTextField(
                            value = customPreviewText,
                            onValueChange = { customPreviewText = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 21.sp,
                                lineHeight = 28.sp,
                                fontFamily = activeFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 4
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Column {
                            Text(
                                text = "Uppercase (All Caps)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = XFontTypography.previewLabel300,
                                fontWeight = FontWeight.Light,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val uppercaseText = (if (customPreviewText.isNotBlank()) customPreviewText else defaultPreviewSentence).uppercase()
                            Text(
                                text = uppercaseText,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp),
                                fontFamily = activeFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (!targetPreview.isVariable) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Column {
                                Text(
                                    text = "Emoji Glyph Support",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = XFontTypography.previewLabel300,
                                    fontWeight = FontWeight.Light,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "\uD83D\uDE02 ❤️ \uD83E\uDD7A \uD83D\uDE2D \uD83D\uDE0D ✨ \uD83D\uDD25 \uD83D\uDE0A \uD83D\uDC80 \uD83D\uDC4D \uD83E\uDD73 \uD83D\uDE34 \uD83E\uDD29 \uD83D\uDE44 \uD83D\uDE4F",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp, lineHeight = 30.sp),
                                    fontFamily = activeFontFamily
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Column {
                            Text(
                                text = "Numerals",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = XFontTypography.previewLabel300,
                                fontWeight = FontWeight.Light,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "0 1 2 3 4 5 6 7 8 9",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
                                fontFamily = activeFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
