package com.example.extensions

/**
 * Translates Firefox WebExtension permission identifiers and host match patterns
 * into plain-language security explanations and risk levels.
 */
object ExtensionPermissionExplainer {

    private val UNSUPPORTED_OR_PARTIAL_ANDROID_APIS = mapOf(
        "devtools" to "Developer Tools panels are not available on Android GeckoView.",
        "sidebarAction" to "Sidebars are desktop-only in Firefox and not rendered on Android.",
        "theme" to "Browser chrome theming is partially supported on Android GeckoView.",
        "windows" to "Multi-window desktop APIs are limited to tabs on Android.",
        "sessions" to "Desktop session restore APIs have limited support on Android.",
        "nativeMessaging" to "Only built-in app extensions can communicate via native messaging.",
        "bookmarks" to "Browser bookmarks API may be unsupported without host integration.",
        "history" to "Browser history API has limited integration on Android GeckoView.",
        "commands" to "Keyboard shortcut commands are limited on touch devices.",
        "omnibox" to "Desktop omnibox keywords are not exposed in mobile address bars.",
    )

    fun explainPermission(raw: String): ExtensionPermissionInfo {
        val trimmed = raw.trim()
        return when (trimmed) {
            "<all_urls>" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Access your data for all websites",
                explanation = "Can read and modify content, scripts, and requests on every website you visit.",
                risk = PermissionRiskLevel.HIGH,
                isOrigin = true,
            )
            "tabs" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Access browser tabs",
                explanation = "Can see the URL, title, and loading state of your open browser tabs.",
                risk = PermissionRiskLevel.MEDIUM,
            )
            "activeTab" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Access current tab when invoked",
                explanation = "Temporarily accesses the active webpage only when you tap the extension button.",
                risk = PermissionRiskLevel.LOW,
            )
            "storage" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Store extension data",
                explanation = "Saves extension settings and local state inside browser storage.",
                risk = PermissionRiskLevel.LOW,
            )
            "cookies" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Access and modify cookies",
                explanation = "Can read and change website cookies, which may include active login sessions.",
                risk = PermissionRiskLevel.HIGH,
            )
            "webRequest" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Inspect web traffic",
                explanation = "Observes network requests made by websites you load.",
                risk = PermissionRiskLevel.HIGH,
            )
            "webRequestBlocking" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Block or modify web requests",
                explanation = "Can cancel, redirect, or rewrite requests and headers in real time (used by ad blockers).",
                risk = PermissionRiskLevel.HIGH,
            )
            "declarativeNetRequest", "declarativeNetRequestWithHostAccess" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Filter network requests declaratively",
                explanation = "Uses browser-enforced rules to block or redirect trackers and ads.",
                risk = PermissionRiskLevel.MEDIUM,
            )
            "downloads" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Manage downloads",
                explanation = "Can initiate, monitor, or inspect files downloaded by the browser.",
                risk = PermissionRiskLevel.MEDIUM,
            )
            "clipboardRead" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Read clipboard contents",
                explanation = "Can read text or data you have copied to the Android clipboard.",
                risk = PermissionRiskLevel.HIGH,
            )
            "clipboardWrite" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Write to clipboard",
                explanation = "Can copy text to your device clipboard when triggered.",
                risk = PermissionRiskLevel.LOW,
            )
            "notifications" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Display notifications",
                explanation = "Can show alerts or status notifications on your device.",
                risk = PermissionRiskLevel.LOW,
            )
            "history" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Access browsing history",
                explanation = "Can read or modify records of websites you have visited.",
                risk = PermissionRiskLevel.HIGH,
            )
            "contextMenus", "menus" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Add context menu items",
                explanation = "Adds extension actions to long-press/context menus.",
                risk = PermissionRiskLevel.LOW,
            )
            "privacy" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Control browser privacy settings",
                explanation = "Can adjust tracking, cookie, and network privacy preferences.",
                risk = PermissionRiskLevel.HIGH,
            )
            "alarms" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Schedule background timers",
                explanation = "Runs periodic extension checks or rule updates.",
                risk = PermissionRiskLevel.LOW,
            )
            "scripting" -> ExtensionPermissionInfo(
                rawName = trimmed,
                title = "Run scripts in webpages",
                explanation = "Can inject JavaScript or CSS into websites it has access to.",
                risk = PermissionRiskLevel.HIGH,
            )
            else -> if (isOriginPattern(trimmed)) {
                explainOrigin(trimmed)
            } else {
                ExtensionPermissionInfo(
                    rawName = trimmed,
                    title = "Permission: $trimmed",
                    explanation = UNSUPPORTED_OR_PARTIAL_ANDROID_APIS[trimmed]
                        ?: "Requests the \"$trimmed\" Firefox WebExtension API capability.",
                    risk = PermissionRiskLevel.MEDIUM,
                )
            }
        }
    }

    fun explainOrigin(origin: String): ExtensionPermissionInfo {
        val cleaned = origin.trim()
        val isWildcard = cleaned == "<all_urls>" || cleaned.contains("://*/*") || cleaned.contains("*://*/*")
        return ExtensionPermissionInfo(
            rawName = cleaned,
            title = if (isWildcard) "Access all websites" else "Access data on $cleaned",
            explanation = if (isWildcard) {
                "Allows reading and modifying content on any HTTP/HTTPS webpage you open."
            } else {
                "Allows reading and modifying content on pages matching $cleaned."
            },
            risk = if (isWildcard) PermissionRiskLevel.HIGH else PermissionRiskLevel.MEDIUM,
            isOrigin = true,
        )
    }

    fun isOriginPattern(value: String): Boolean =
        value == "<all_urls>" ||
            value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("*://") ||
            value.startsWith("ws://") ||
            value.startsWith("wss://")

    fun assessCompatibility(
        permissions: List<String>,
        manifestVersion: Int = 2,
    ): Pair<ExtensionCompatibilityStatus, String> {
        val unsupported = permissions.filter {
            it in setOf("devtools", "sidebarAction", "nativeMessaging", "omnibox")
        }
        val partial = permissions.filter {
            it in setOf("theme", "windows", "sessions", "bookmarks", "history", "commands")
        }
        return when {
            unsupported.isNotEmpty() -> {
                val list = unsupported.joinToString(", ")
                ExtensionCompatibilityStatus.UNSUPPORTED_API to
                    "Uses desktop-oriented APIs not fully supported on GeckoView Android: $list"
            }
            partial.isNotEmpty() -> {
                val list = partial.joinToString(", ")
                ExtensionCompatibilityStatus.PARTIALLY_SUPPORTED to
                    "Some APIs have partial support on GeckoView Android: $list"
            }
            manifestVersion >= 3 -> {
                ExtensionCompatibilityStatus.COMPATIBLE to
                    "Manifest V3 extension — core GeckoView APIs supported (desktop-only APIs are best-effort)."
            }
            else -> {
                ExtensionCompatibilityStatus.COMPATIBLE to
                    "Compatible with Firefox for Android / GeckoView WebExtensions API."
            }
        }
    }
}
