package com.example.ui.components

import com.example.ui.design.TsAnimatedVisibility as AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import com.example.ui.design.TsCircularProgressIndicator as CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.design.LocalReducedMotion
import com.example.browser.BlockReason
import com.example.browser.BlockedEvent
import com.example.browser.UrlUtils
import com.example.ui.design.TsRadius
import com.example.ui.design.TsSeekLine

@Composable
fun BrowserTopBar(
    currentUrl: String,
    pageTitle: String,
    isLoading: Boolean,
    progress: Int,
    isBookmarked: Boolean,
    isAdBlockActive: Boolean,
    isDesktopMode: Boolean,
    hasSslError: Boolean,
    isEditingAddress: Boolean,
    isInBottomZone: Boolean = false,
    heightDp: Int = com.example.browser.BarHeightRegistry.specFor(
        com.example.browser.BrowserBarBlock.ADDRESS_BAR,
    ).defaultHeightDp,
    onAddressFocusChange: (Boolean) -> Unit,
    onSubmitAddress: (String) -> Unit,
    onShieldClick: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenMenu: (() -> Unit)? = null,
) {
    val clampedHeightDp = com.example.browser.BarHeightRegistry.clamp(
        com.example.browser.BrowserBarBlock.ADDRESS_BAR,
        heightDp,
    )
    val pillHeightDp = (clampedHeightDp - 14).coerceIn(6, 56)
    val isHome = UrlUtils.isHomeUrl(currentUrl)
    val isHttps = UrlUtils.isHttps(currentUrl)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = if (isHome) "" else UrlUtils.displayHostOrUrl(currentUrl),
            ),
        )
    }
    var hasGainedFocusInSession by remember(isEditingAddress) { mutableStateOf(false) }

    LaunchedEffect(currentUrl, isEditingAddress) {
        if (!isEditingAddress) {
            val display = if (isHome) "" else UrlUtils.displayHostOrUrl(currentUrl)
            textFieldValue = TextFieldValue(text = display, selection = TextRange.Zero)
        }
    }

    LaunchedEffect(isEditingAddress) {
        if (isEditingAddress) {
            val fullUrl = if (isHome) "" else currentUrl
            textFieldValue = TextFieldValue(
                text = fullUrl,
                selection = TextRange(0, fullUrl.length),
            )
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    fun submitCurrentAddress() {
        val submitted = textFieldValue.text
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onAddressFocusChange(false)
        onSubmitAddress(submitted)
    }

    if (isHome && !isEditingAddress && !isInBottomZone) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(clampedHeightDp.dp)
                .clipToBounds()
                .zIndex(2f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(clampedHeightDp.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.trueseekr_brand_logo),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onShieldClick)
                        .testTag("shield_button"),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    val pillContainerColor = if (isAdBlockActive) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    val pillBorderColor = if (isAdBlockActive) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    }
                    val pillContentColor = if (isAdBlockActive) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(TsRadius.pill),
                        color = pillContainerColor,
                        border = BorderStroke(1.dp, pillBorderColor),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isAdBlockActive) {
                                    Icons.Rounded.Shield
                                } else {
                                    Icons.Outlined.Shield
                                },
                                contentDescription = stringResource(R.string.cd_security_shield),
                                tint = pillContentColor,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(
                                    if (isAdBlockActive) {
                                        R.string.home_adblock_active_badge
                                    } else {
                                        R.string.home_adblock_inactive_badge
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = pillContentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (onOpenMenu != null) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_bar_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_menu),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        return
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.zIndex(2f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isInBottomZone) {
                if (isLoading) {
                    val fraction = (progress.coerceIn(5, 100)) / 100f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                } else {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(clampedHeightDp.dp)
                    .clipToBounds()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onShieldClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("shield_button"),
                ) {
                    val shieldTint = when {
                        hasSslError -> MaterialTheme.colorScheme.error
                        isHome -> MaterialTheme.colorScheme.primary
                        isHttps && isAdBlockActive -> MaterialTheme.colorScheme.secondary
                        isHttps -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                    val shieldIcon = when {
                        hasSslError -> Icons.Rounded.GppBad
                        isAdBlockActive && isHttps -> Icons.Rounded.Security
                        isAdBlockActive -> Icons.Rounded.Shield
                        isHttps -> Icons.Rounded.Lock
                        else -> Icons.Outlined.Shield
                    }
                    Icon(
                        imageVector = shieldIcon,
                        contentDescription = stringResource(R.string.cd_security_shield),
                        tint = shieldTint,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(TsRadius.cardLarge),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = if (isEditingAddress) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(pillHeightDp.dp)
                        .clickable {
                            if (!isEditingAddress) {
                                onAddressFocusChange(true)
                            } else {
                                val len = textFieldValue.text.length
                                textFieldValue = textFieldValue.copy(selection = TextRange(0, len))
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            }
                        }
                        .testTag("address_bar_container"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isEditingAddress) {
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { textFieldValue = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { submitCurrentAddress() },
                                    onDone = { submitCurrentAddress() },
                                    onSearch = { submitCurrentAddress() },
                                    onSend = { submitCurrentAddress() },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) {
                                            if (keyEvent.type == KeyEventType.KeyUp) {
                                                submitCurrentAddress()
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    .onFocusChanged { state ->
                                        if (state.isFocused) {
                                            hasGainedFocusInSession = true
                                            val len = textFieldValue.text.length
                                            if (textFieldValue.selection != TextRange(0, len) && len > 0) {
                                                textFieldValue = textFieldValue.copy(
                                                    selection = TextRange(0, len),
                                                )
                                            }
                                            keyboardController?.show()
                                        } else if (hasGainedFocusInSession && isEditingAddress) {
                                            keyboardController?.hide()
                                            onAddressFocusChange(false)
                                        }
                                    }
                                    .testTag("address_input"),
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (textFieldValue.text.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.address_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            if (textFieldValue.text.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        textFieldValue = TextFieldValue("")
                                        focusRequester.requestFocus()
                                        keyboardController?.show()
                                    },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("clear_address_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_address),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            if (isDesktopMode && !isHome) {
                                Icon(
                                    imageVector = Icons.Rounded.DesktopWindows,
                                    contentDescription = stringResource(R.string.tabs_desktop_badge),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(14.dp),
                                )
                            }
                            val displayLabel = when {
                                isHome -> stringResource(R.string.address_hint)
                                pageTitle.isNotBlank() && !pageTitle.startsWith("http") ->
                                    UrlUtils.displayHostOrUrl(currentUrl)
                                else -> UrlUtils.displayHostOrUrl(currentUrl)
                            }
                            Text(
                                text = displayLabel,
                                style = if (isHome) {
                                    MaterialTheme.typography.bodyMedium
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                color = if (isHome) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("address_display"),
                            )
                        }
                    }
                }

                if (!isHome && !isEditingAddress) {
                    IconButton(
                        onClick = onBookmarkToggle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bookmark_button"),
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = stringResource(R.string.cd_bookmark_toggle),
                            tint = if (isBookmarked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (!isHome) {
                    IconButton(
                        onClick = onReloadOrStop,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reload_stop_button"),
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = stringResource(
                                if (isLoading) R.string.cd_stop else R.string.cd_reload,
                            ),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else if (onOpenMenu == null) {
                    Spacer(modifier = Modifier.width(6.dp))
                }
                if (onOpenMenu != null) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_bar_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_menu),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (!isInBottomZone) {
                if (isLoading) {
                    val fraction = (progress.coerceIn(5, 100)) / 100f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                } else {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun PopupBlockedBanner(
    blockedEvent: BlockedEvent?,
    onAllowOnce: () -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = blockedEvent != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        if (blockedEvent != null) {
            val message = when (blockedEvent.reason) {
                BlockReason.NEW_WINDOW -> {
                    if (blockedEvent.host.isNotBlank()) {
                        stringResource(R.string.popup_blocked_window_host, blockedEvent.host)
                    } else {
                        stringResource(R.string.popup_blocked_window)
                    }
                }

                BlockReason.CROSS_DOMAIN_REDIRECT,
                BlockReason.EXTERNAL_SCHEME_REDIRECT -> {
                    stringResource(R.string.popup_blocked_redirect_host, blockedEvent.host)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("popup_blocked_bar"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!blockedEvent.url.isNullOrBlank()) {
                        TextButton(
                            onClick = onAllowOnce,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("allow_once_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.popup_allow_once),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dismiss_popup_bar_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun isDestinationNavAction(actionId: String): Boolean = when (com.example.browser.BrowserActionId.fromId(actionId)) {
    com.example.browser.BrowserActionId.HOME,
    com.example.browser.BrowserActionId.TABS,
    com.example.browser.BrowserActionId.LIBRARY,
    com.example.browser.BrowserActionId.BOOKMARKS,
    com.example.browser.BrowserActionId.HISTORY,
    com.example.browser.BrowserActionId.DOWNLOADS,
    com.example.browser.BrowserActionId.EXTENSIONS,
    com.example.browser.BrowserActionId.SETTINGS,
    com.example.browser.BrowserActionId.PROCESS_CENTER,
    com.example.browser.BrowserActionId.PROCESS_LOGS,
    com.example.browser.BrowserActionId.RECENT_PAGES,
    com.example.browser.BrowserActionId.TAB_GROUPS,
    com.example.browser.BrowserActionId.SAVE_MANGA,
    -> true
    else -> false
}

@Composable
private fun navPillLabelFor(
    actionId: String,
    cometRingState: com.example.browser.ProcessCometRingState,
): String {
    val actionEnum = com.example.browser.BrowserActionId.fromId(actionId)
    return when (actionEnum) {
        com.example.browser.BrowserActionId.HOME -> stringResource(R.string.nav_pill_home)
        com.example.browser.BrowserActionId.TABS -> stringResource(R.string.nav_pill_tabs)
        com.example.browser.BrowserActionId.LIBRARY -> stringResource(R.string.menu_library)
        com.example.browser.BrowserActionId.SETTINGS -> stringResource(R.string.nav_pill_setting)
        com.example.browser.BrowserActionId.PROCESS_CENTER -> stringResource(R.string.nav_pill_jobs)
        else -> {
            val spec = com.example.browser.BrowserActionRegistry.find(actionId)
            spec?.let { stringResource(it.labelRes) } ?: actionId
        }
    }
}

@Composable
fun BrowserBottomBar(
    buttonIds: List<String>,
    shortPressActions: Map<String, String> = emptyMap(),
    longPressActions: Map<String, String> = emptyMap(),
    hapticsEnabled: Boolean = true,
    showHoldProgressIndicator: Boolean = true,
    processButtonIndicator: com.example.browser.ProcessButtonIndicator =
        com.example.browser.ProcessButtonIndicator.Idle,
    processWidgetState: com.example.browser.MiniProcessWidgetState? = null,
    processCometState: com.example.browser.ProcessCometRingState =
        com.example.browser.ProcessCometRingState.Idle,
    processWidgetDisplayMode: com.example.browser.ProcessWidgetDisplayMode =
        com.example.browser.ProcessWidgetDisplayMode.STANDARD,
    processWidgetAnimationsEnabled: Boolean = true,
    displayModes: Map<String, com.example.browser.NavItemDisplayMode> = emptyMap(),
    mediaState: com.example.media.BrowserMediaUiState? = null,
    isMediaCircleHidden: Boolean = false,
    hideMediaButtonGlyph: Boolean = false,
    onRestoreMediaCircle: () -> Unit = {},
    isHome: Boolean,
    isLoading: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    canSaveManga: Boolean,
    mangaJobActive: Boolean,
    mangaJobProgressText: String?,
    isDesktopMode: Boolean,
    isAdBlockActive: Boolean,
    tabCount: Int,
    showBottomDivider: Boolean = false,
    heightDp: Int = com.example.browser.BarHeightRegistry.specFor(
        com.example.browser.BrowserBarBlock.BUTTON_BAR,
    ).defaultHeightDp,
    selectedDestinationId: String? = null,
    deckContent: (@Composable () -> Unit)? = null,
    onMediaButtonBoundsChanged: ((Rect) -> Unit)? = null,
    onMediaSlotCenterXFractionChanged: ((Float) -> Unit)? = null,
    onExecuteAction: (String) -> Unit,
) {
    val clampedHeightDp = com.example.browser.BarHeightRegistry.clamp(
        com.example.browser.BrowserBarBlock.BUTTON_BAR,
        heightDp,
    )
    val sanitizedConfig = remember(buttonIds, shortPressActions, longPressActions, displayModes) {
        com.example.browser.BrowserCustomLayoutManager()
            .sanitize(
                com.example.browser.BrowserCustomLayoutConfig(
                    bottomBarIds = buttonIds,
                    menuIds = emptyList(),
                    shortPressActions = shortPressActions,
                    longPressActions = longPressActions,
                    displayModes = displayModes,
                ),
            )
    }
    val reducedMotion = LocalReducedMotion.current
    val colorScheme = MaterialTheme.colorScheme
    val showLabels = clampedHeightDp >= 56
    val pillHeightDp = (clampedHeightDp - 16).coerceIn(28, (clampedHeightDp - 8).coerceAtLeast(28)).dp

    val resolvedWidgetState = processWidgetState ?: when (processButtonIndicator) {
        com.example.browser.ProcessButtonIndicator.Idle ->
            com.example.browser.MiniProcessWidgetState.Idle
        com.example.browser.ProcessButtonIndicator.SingleActive ->
            com.example.browser.MiniProcessWidgetState.Running(
                jobName = stringResource(R.string.nav_action_process_center),
                progressPercent = null,
                completedItems = 0,
                totalItems = 0,
                activeCount = 1,
            )
        is com.example.browser.ProcessButtonIndicator.MultiActive ->
            com.example.browser.MiniProcessWidgetState.Running(
                jobName = stringResource(R.string.nav_action_process_center),
                progressPercent = null,
                completedItems = 0,
                totalItems = 0,
                activeCount = processButtonIndicator.count,
            )
        com.example.browser.ProcessButtonIndicator.Warning ->
            com.example.browser.MiniProcessWidgetState.Warning(activeCount = 1, isError = false)
        com.example.browser.ProcessButtonIndicator.Error ->
            com.example.browser.MiniProcessWidgetState.Warning(activeCount = 1, isError = true)
    }

    // Track last selected destination button; starts on HOME if present
    var localSelectedId by remember {
        mutableStateOf(
            if (com.example.browser.BrowserActionId.HOME.id in sanitizedConfig.bottomBarIds) {
                com.example.browser.BrowserActionId.HOME.id
            } else {
                sanitizedConfig.bottomBarIds.firstOrNull { isDestinationNavAction(it) }
            },
        )
    }
    LaunchedEffect(selectedDestinationId) {
        if (selectedDestinationId != null && selectedDestinationId in sanitizedConfig.bottomBarIds && isDestinationNavAction(selectedDestinationId)) {
            localSelectedId = selectedDestinationId
        }
    }
    val activeSelectedId = localSelectedId?.takeIf { it in sanitizedConfig.bottomBarIds }
        ?: sanitizedConfig.bottomBarIds.firstOrNull { isDestinationNavAction(it) }
    val selectedIndex = sanitizedConfig.bottomBarIds.indexOf(activeSelectedId)

    // Per-button flash trigger for momentary actions (never steal the pill)
    var flashButtonId by remember { mutableStateOf<String?>(null) }
    var flashSeq by remember { mutableIntStateOf(0) }
    val flashAlpha = remember { Animatable(0f) }
    val nudgeScale = remember { Animatable(1f) }
    LaunchedEffect(flashSeq) {
        if (flashSeq > 0) {
            if (reducedMotion) {
                flashAlpha.snapTo(0.22f)
                flashAlpha.animateTo(0f, tween(80))
                nudgeScale.snapTo(1f)
            } else {
                flashAlpha.snapTo(0.32f)
                nudgeScale.snapTo(1.16f)
                flashAlpha.animateTo(0f, tween(280))
                nudgeScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 480f))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("browser_button_bar"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Optional unified Media Deck panel above the button row inside the same rounded container
                if (deckContent != null) {
                    deckContent()
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(clampedHeightDp.dp)
                        .clipToBounds()
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val items = sanitizedConfig.bottomBarIds
                    val count = items.size.coerceAtLeast(1)
                    val availableWidth = maxWidth
                    val targetPillWidth = computeNavPillWidthDp(
                        innerWidthDp = availableWidth.value,
                        itemCount = count,
                    ).dp
                    val targetUnselectedWidth = if (selectedIndex >= 0 && count > 1) {
                        ((availableWidth - targetPillWidth) / (count - 1)).coerceAtLeast(0.dp)
                    } else {
                        availableWidth / count
                    }
                    // Report exact normalized center X of the MEDIA_PLAYER slot relative to the full bar width
                    val mediaSlotIndex = items.indexOf(com.example.browser.BrowserActionId.MEDIA_PLAYER.id)
                    val reportedMediaCenterFraction = remember(
                        mediaSlotIndex,
                        selectedIndex,
                        availableWidth,
                        targetPillWidth,
                        targetUnselectedWidth,
                    ) {
                        if (mediaSlotIndex < 0) {
                            null
                        } else {
                            val innerStartDp = 8f
                            val barWidthDp = (availableWidth.value + 16f).coerceAtLeast(1f)
                            var cursorDp = innerStartDp
                            for (i in 0 until mediaSlotIndex) {
                                cursorDp += if (i == selectedIndex) targetPillWidth.value else targetUnselectedWidth.value
                            }
                            val slotW = if (mediaSlotIndex == selectedIndex) targetPillWidth.value else targetUnselectedWidth.value
                            ((cursorDp + slotW / 2f) / barWidthDp).coerceIn(0.05f, 0.95f)
                        }
                    }
                    LaunchedEffect(reportedMediaCenterFraction) {
                        if (reportedMediaCenterFraction != null) {
                            onMediaSlotCenterXFractionChanged?.invoke(reportedMediaCenterFraction)
                        }
                    }

                    // Sliding pill leading & trailing edges:
                    // leading spring(520, 0.79), trailing spring(230, 0.89)
                    val pillTargetStartDp = if (selectedIndex >= 0) {
                        targetUnselectedWidth * selectedIndex
                    } else {
                        0.dp
                    }
                    val pillTargetEndDp = pillTargetStartDp + targetPillWidth

                    var prevIndex by remember { mutableIntStateOf(selectedIndex) }
                    val movingRight = selectedIndex >= prevIndex
                    LaunchedEffect(selectedIndex) {
                        prevIndex = selectedIndex
                    }

                    val pillStartDp by animateDpAsState(
                        targetValue = pillTargetStartDp,
                        animationSpec = if (reducedMotion) {
                            tween(60)
                        } else if (movingRight) {
                            spring(dampingRatio = 0.89f, stiffness = 230f) // trailing
                        } else {
                            spring(dampingRatio = 0.79f, stiffness = 520f) // leading
                        },
                        label = "nav_pill_start",
                    )
                    val pillEndDp by animateDpAsState(
                        targetValue = pillTargetEndDp,
                        animationSpec = if (reducedMotion) {
                            tween(60)
                        } else if (movingRight) {
                            spring(dampingRatio = 0.79f, stiffness = 520f) // leading
                        } else {
                            spring(dampingRatio = 0.89f, stiffness = 230f) // trailing
                        },
                        label = "nav_pill_end",
                    )

                    // Sliding primary pill rendered behind the button row
                    if (selectedIndex >= 0) {
                        val animatedPillWidth = (pillEndDp - pillStartDp).coerceAtLeast(24.dp)
                        Box(
                            modifier = Modifier
                                .offset(x = pillStartDp)
                                .width(animatedPillWidth)
                                .height(pillHeightDp)
                                .background(
                                    color = colorScheme.primary,
                                    shape = RoundedCornerShape(28.dp),
                                )
                                .testTag("nav_selected_pill"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEachIndexed { idx, buttonId ->
                            val spec = com.example.browser.BrowserActionRegistry.find(buttonId) ?: return@forEachIndexed
                            val actionEnum = com.example.browser.BrowserActionId.fromId(buttonId)
                            val isSelected = idx == selectedIndex
                            val isDestination = isDestinationNavAction(buttonId)
                            val itemTargetWidth = if (isSelected) targetPillWidth else targetUnselectedWidth
                            val animatedItemWidth by animateDpAsState(
                                targetValue = itemTargetWidth,
                                animationSpec = if (reducedMotion) {
                                    tween(60)
                                } else {
                                    spring(dampingRatio = 0.83f, stiffness = 420f)
                                },
                                label = "nav_item_w_$buttonId",
                            )

                            val shortId = sanitizedConfig.shortPressActionFor(buttonId)
                            val longId = sanitizedConfig.longPressActionFor(buttonId)
                            val shortSpec = com.example.browser.BrowserActionRegistry.find(shortId) ?: spec
                            val longSpec = if (longId != com.example.browser.BrowserActionId.NONE.id) {
                                com.example.browser.BrowserActionRegistry.find(longId)
                            } else {
                                null
                            }
                            val hasLongPress = longSpec != null
                            val shortEnabled = when (com.example.browser.BrowserActionId.fromId(shortId)) {
                                com.example.browser.BrowserActionId.BACK -> canGoBack
                                com.example.browser.BrowserActionId.FORWARD -> canGoForward
                                com.example.browser.BrowserActionId.RELOAD -> !isHome
                                com.example.browser.BrowserActionId.SAVE_MANGA -> canSaveManga || mangaJobActive
                                else -> true
                            }
                            val buttonTag = when (actionEnum) {
                                com.example.browser.BrowserActionId.BACK -> "back_button"
                                com.example.browser.BrowserActionId.FORWARD -> "forward_button"
                                com.example.browser.BrowserActionId.HOME -> "home_button"
                                com.example.browser.BrowserActionId.SAVE_MANGA -> "save_manga_button"
                                com.example.browser.BrowserActionId.TABS -> "tabs_button"
                                com.example.browser.BrowserActionId.PROCESS_CENTER -> "process_center_button"
                                com.example.browser.BrowserActionId.MENU -> "menu_button"
                                com.example.browser.BrowserActionId.RELOAD -> "bottom_action_reload"
                                com.example.browser.BrowserActionId.DESKTOP_MODE -> "bottom_action_desktop_mode"
                                com.example.browser.BrowserActionId.ADBLOCK -> "bottom_action_adblock"
                                else -> "bottom_action_${spec.id}"
                            }
                            val badgeSuffix = when (actionEnum) {
                                com.example.browser.BrowserActionId.PROCESS_CENTER ->
                                    miniProcessWidgetSemanticsSuffix(resolvedWidgetState)
                                com.example.browser.BrowserActionId.MENU ->
                                    processCometRingSemanticsSuffix(processCometState)
                                else -> ""
                            }
                            val baseCd = if (actionEnum == com.example.browser.BrowserActionId.MENU) {
                                stringResource(R.string.nav_app_icon_menu_cd)
                            } else {
                                stringResource(spec.labelRes)
                            }
                            val shortLabel = stringResource(shortSpec.labelRes)
                            val longLabel = longSpec?.let { stringResource(it.labelRes) }
                            val cdText = baseCd + badgeSuffix
                            val contentTint = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface
                            val isFlashing = flashButtonId == buttonId

                            val expandActionLabel = stringResource(R.string.media_action_expand)
                            val canSwipeUpMedia = actionEnum == com.example.browser.BrowserActionId.MEDIA_PLAYER &&
                                isMediaCircleHidden &&
                                mediaState?.isActive == true
                            SmartNavigationButton(
                                contentDescription = cdText,
                                shortPressLabel = shortLabel,
                                longPressLabel = longLabel,
                                hasLongPress = hasLongPress,
                                shortPressEnabled = shortEnabled,
                                longPressEnabled = hasLongPress,
                                hapticsEnabled = hapticsEnabled,
                                showHoldProgressIndicator = showHoldProgressIndicator,
                                testTag = buttonTag,
                                onShortPress = {
                                    if (canSwipeUpMedia) {
                                        flashButtonId = buttonId
                                        flashSeq++
                                        onRestoreMediaCircle()
                                    } else {
                                        if (isDestination) {
                                            localSelectedId = buttonId
                                        } else {
                                            flashButtonId = buttonId
                                            flashSeq++
                                        }
                                        onExecuteAction(shortId)
                                    }
                                },
                                onLongPress = {
                                    if (longSpec != null) {
                                        onExecuteAction(longSpec.id)
                                    }
                                },
                                onSwipeUp = if (canSwipeUpMedia) {
                                    {
                                        flashButtonId = buttonId
                                        flashSeq++
                                        onRestoreMediaCircle()
                                    }
                                } else {
                                    null
                                },
                                swipeUpThresholdDp = MEDIA_SWIPE_THRESHOLD_DP.toFloat(),
                                extraCustomActions = if (canSwipeUpMedia) {
                                    listOf(
                                        CustomAccessibilityAction(label = expandActionLabel) {
                                            onRestoreMediaCircle()
                                            true
                                        },
                                    )
                                } else {
                                    emptyList()
                                },
                                modifier = Modifier
                                    .width(animatedItemWidth)
                                    .height(pillHeightDp.coerceAtLeast(48.dp).coerceAtMost(clampedHeightDp.dp))
                                    .then(
                                        if (actionEnum == com.example.browser.BrowserActionId.MEDIA_PLAYER &&
                                            onMediaButtonBoundsChanged != null
                                        ) {
                                            Modifier.onGloballyPositioned { coords ->
                                                onMediaButtonBoundsChanged(coords.boundsInWindow())
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clipToBounds(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    // Momentary circular flash background (never moves the pill)
                                    if (isFlashing && flashAlpha.value > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    color = colorScheme.primary.copy(alpha = flashAlpha.value),
                                                    shape = CircleShape,
                                                ),
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .graphicsLayer {
                                                if (isFlashing) {
                                                    val s = nudgeScale.value
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                            },
                                    ) {
                                        when (actionEnum) {
                                            com.example.browser.BrowserActionId.BACK,
                                            com.example.browser.BrowserActionId.FORWARD,
                                            -> Icon(
                                                imageVector = spec.icon,
                                                contentDescription = null,
                                                tint = if (shortEnabled) {
                                                    contentTint
                                                } else {
                                                    contentTint.copy(alpha = 0.35f)
                                                },
                                                modifier = Modifier.size(22.dp),
                                            )

                                            com.example.browser.BrowserActionId.SAVE_MANGA -> {
                                                if (mangaJobActive) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = contentTint,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = spec.icon,
                                                        contentDescription = null,
                                                        tint = if (canSaveManga) {
                                                            if (isSelected) colorScheme.onPrimary else colorScheme.primary
                                                        } else {
                                                            contentTint.copy(alpha = 0.45f)
                                                        },
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
                                            }

                                            com.example.browser.BrowserActionId.TABS -> Surface(
                                                shape = RoundedCornerShape(TsRadius.chip),
                                                color = if (isSelected) colorScheme.onPrimary.copy(alpha = 0.16f) else colorScheme.surfaceVariant,
                                                border = BorderStroke(1.5.dp, contentTint),
                                                modifier = Modifier.size(22.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = if (tabCount > 99) "99+" else tabCount.toString(),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = contentTint,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }

                                            com.example.browser.BrowserActionId.PROCESS_CENTER -> {
                                                val mode = sanitizedConfig.displayModeFor(buttonId)
                                                if (mode == com.example.browser.NavItemDisplayMode.ICON_ONLY || isSelected) {
                                                    ProcessCenterNavIcon(
                                                        spec = spec,
                                                        indicator = com.example.browser.miniProcessStateToIndicator(resolvedWidgetState),
                                                    )
                                                } else {
                                                    MiniProcessWidget(
                                                        state = resolvedWidgetState,
                                                        displayMode = when (mode) {
                                                            com.example.browser.NavItemDisplayMode.PROCESS_BAR ->
                                                                com.example.browser.ProcessWidgetDisplayMode.COMPACT
                                                            com.example.browser.NavItemDisplayMode.COMBINED_WIDGET ->
                                                                com.example.browser.ProcessWidgetDisplayMode.EXPANDED
                                                            else -> processWidgetDisplayMode
                                                        },
                                                        animationsEnabled = processWidgetAnimationsEnabled && !reducedMotion,
                                                    )
                                                }
                                            }

                                            com.example.browser.BrowserActionId.MEDIA_PLAYER -> {
                                                val mState = mediaState ?: com.example.media.BrowserMediaUiState()
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .testTag("media_button_glyph_slot"),
                                                ) {
                                                    if (!hideMediaButtonGlyph) {
                                                        val mode = sanitizedConfig.displayModeFor(buttonId)
                                                        if (mode == com.example.browser.NavItemDisplayMode.ICON_ONLY || mState.isActive || isMediaCircleHidden) {
                                                            Icon(
                                                                imageVector = spec.icon,
                                                                contentDescription = null,
                                                                tint = if (mState.isActive) {
                                                                    if (isSelected) colorScheme.onPrimary else colorScheme.primary
                                                                } else {
                                                                    contentTint
                                                                },
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .testTag("media_button_glyph_icon"),
                                                            )
                                                        } else {
                                                            MiniMediaWidget(
                                                                state = mState,
                                                                showBar = mode == com.example.browser.NavItemDisplayMode.PROCESS_BAR ||
                                                                    mode == com.example.browser.NavItemDisplayMode.COMBINED_WIDGET,
                                                            )
                                                        }
                                                        // Small primary indicator dot when floating media circle is hidden
                                                        if (isMediaCircleHidden && mState.isActive) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .offset(x = 3.dp, y = (-3).dp)
                                                                    .size(7.dp)
                                                                    .background(
                                                                        color = if (isSelected) colorScheme.onPrimary else colorScheme.primary,
                                                                        shape = CircleShape,
                                                                    )
                                                                    .testTag("media_hidden_dot"),
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            com.example.browser.BrowserActionId.MENU ->
                                                ProcessCometRing(
                                                    state = processCometState,
                                                    onSelectedPill = isSelected,
                                                    animationsEnabled = processWidgetAnimationsEnabled && !reducedMotion,
                                                    ringContainerSize = if (isSelected) 38.dp else 44.dp,
                                                    iconSize = 26.dp,
                                                )

                                            com.example.browser.BrowserActionId.RELOAD -> Icon(
                                                imageVector = if (isLoading) Icons.Rounded.Close else spec.icon,
                                                contentDescription = null,
                                                tint = if (shortEnabled) contentTint else contentTint.copy(alpha = 0.35f),
                                                modifier = Modifier.size(22.dp),
                                            )

                                            com.example.browser.BrowserActionId.DESKTOP_MODE -> Icon(
                                                imageVector = spec.icon,
                                                contentDescription = null,
                                                tint = if (isDesktopMode && !isSelected) colorScheme.primary else contentTint,
                                                modifier = Modifier.size(22.dp),
                                            )

                                            com.example.browser.BrowserActionId.ADBLOCK -> Icon(
                                                imageVector = if (isAdBlockActive) Icons.Rounded.Shield else Icons.Outlined.Shield,
                                                contentDescription = null,
                                                tint = if (isAdBlockActive && !isSelected) colorScheme.secondary else contentTint,
                                                modifier = Modifier.size(22.dp),
                                            )

                                            else -> Icon(
                                                imageVector = spec.icon,
                                                contentDescription = null,
                                                tint = contentTint,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }

                                        if (isSelected && showLabels) {
                                            Spacer(modifier = Modifier.width(7.dp))
                                            Text(
                                                text = navPillLabelFor(buttonId, processCometState),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.5.sp,
                                                ),
                                                color = colorScheme.onPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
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

/**
 * Computes the selected pill width matching section B of navbar-media.html:
 * - Formula for N buttons: min(104dp, max(92dp, innerWidth - 48dp * (N - 1)))
 * - Narrow screens never let unselected items drop below 38dp.
 */
fun computeNavPillWidthDp(innerWidthDp: Float, itemCount: Int): Float {
    val count = itemCount.coerceAtLeast(1)
    if (count <= 1) return innerWidthDp.coerceAtLeast(0f)
    val equalWidth = innerWidthDp / count
    val desired = (innerWidthDp - 48f * (count - 1)).coerceIn(92f, 104f)
    val maxAllowed = (innerWidthDp - 38f * (count - 1)).coerceAtLeast(equalWidth)
    return desired.coerceAtMost(maxAllowed).coerceAtLeast(equalWidth)
}

