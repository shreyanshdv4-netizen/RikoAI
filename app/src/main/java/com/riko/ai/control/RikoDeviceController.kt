package com.riko.ai.control

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings

data class ControlExecutionResult(
    val handled: Boolean,
    val spokenFeedback: String,
    val stopConversationRequested: Boolean = false,
    val followUpAiPrompt: String? = null
)

/**
 * Executes voice-triggered Android device control actions (works from both
 * foreground Activity and background RikoBackgroundService).
 */
class RikoDeviceController(private val context: Context) {

    private data class InstalledAppEntry(
        val labelLower: String,
        val displayLabel: String,
        val packageName: String
    )

    @Volatile
    private var cachedApps: List<InstalledAppEntry>? = null
    private var lastCacheTimeMs: Long = 0L

    fun tryExecute(utterance: String): ControlExecutionResult? {
        val intent = RikoCommandParser.parse(utterance) ?: return null
        return when (intent) {
            is RikoControlIntent.StopConversation -> ControlExecutionResult(
                handled = true,
                spokenFeedback = "Got it — pausing continuous conversation. Just say Riko anytime you need me!",
                stopConversationRequested = true
            )
            is RikoControlIntent.OpenApp -> openAppByName(intent.appName)
            is RikoControlIntent.SearchYouTube -> searchOnYouTube(intent.query)
            is RikoControlIntent.InstallApp -> openPlayStoreInstall(intent.appQuery)
            is RikoControlIntent.WebSearch -> performWebSearch(intent.query, intent.alsoAnswerWithAi)
            is RikoControlIntent.ToggleFlashlight -> toggleFlashlight(intent.enable)
            is RikoControlIntent.OpenSystemSettings -> openSettings(intent.section)
        }
    }

    private fun openAppByName(rawName: String): ControlExecutionResult {
        val nameLower = rawName.trim().lowercase()

        // Built-in fast paths for instant <20ms launches
        when (nameLower) {
            "youtube", "you tube" -> {
                if (launchPackageOrWeb("com.google.android.youtube", "https://m.youtube.com")) {
                    return ControlExecutionResult(true, "Opening YouTube for you.")
                }
            }
            "play store", "google play", "google play store" -> {
                if (launchPackageOrWeb("com.android.vending", "https://play.google.com/store")) {
                    return ControlExecutionResult(true, "Opening Google Play Store.")
                }
            }
            "camera" -> {
                val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(camIntent)) {
                    return ControlExecutionResult(true, "Opening Camera.")
                }
            }
            "chrome", "browser", "google chrome" -> {
                if (launchPackageOrWeb("com.android.chrome", "https://www.google.com")) {
                    return ControlExecutionResult(true, "Opening Chrome.")
                }
            }
            "google", "google app" -> {
                if (launchPackageOrWeb("com.google.android.googlequicksearchbox", "https://www.google.com")) {
                    return ControlExecutionResult(true, "Opening Google.")
                }
            }
            "maps", "google maps" -> {
                if (launchPackageOrWeb("com.google.android.apps.maps", "https://maps.google.com")) {
                    return ControlExecutionResult(true, "Opening Google Maps.")
                }
            }
            "gmail", "mail", "email" -> {
                if (launchPackageOrWeb("com.google.android.gm", "https://mail.google.com")) {
                    return ControlExecutionResult(true, "Opening Gmail.")
                }
            }
            "phone", "dialer", "calls" -> {
                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(dialIntent)) {
                    return ControlExecutionResult(true, "Opening Phone dialer.")
                }
            }
        }

        // Check well-known popular apps if installed
        KNOWN_PACKAGES[nameLower]?.let { pkg ->
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStart(launch)) {
                    val pretty = rawName.replaceFirstChar { it.uppercase() }
                    return ControlExecutionResult(true, "Opening $pretty.")
                }
            }
        }

        // Dynamic lookup across all launcher apps installed on the user's Android phone
        val apps = getInstalledApps()
        val matched = apps.firstOrNull { it.labelLower == nameLower }
            ?: apps.firstOrNull { it.labelLower.startsWith(nameLower) }
            ?: apps.firstOrNull { nameLower in it.labelLower || it.labelLower in nameLower }

        if (matched != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(matched.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStart(launch)) {
                    return ControlExecutionResult(true, "Opening ${matched.displayLabel}.")
                }
            }
        }

        // App isn't installed yet -> offer immediate Play Store lookup
        openPlayStoreForQuery(rawName)
        return ControlExecutionResult(
            handled = true,
            spokenFeedback = "$rawName isn't installed on your phone yet, so I opened it on Google Play Store for you."
        )
    }

    private fun searchOnYouTube(query: String): ControlExecutionResult {
        val encoded = Uri.encode(query)
        val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(ytSearchIntent)) {
            val webYt = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=$encoded")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            tryStart(webYt)
        }
        return ControlExecutionResult(
            handled = true,
            spokenFeedback = "Searching YouTube for $query."
        )
    }

    private fun openPlayStoreInstall(appQuery: String): ControlExecutionResult {
        val trimmed = appQuery.trim()
        if (trimmed.isEmpty()) {
            launchPackageOrWeb("com.android.vending", "https://play.google.com/store/apps")
            return ControlExecutionResult(
                handled = true,
                spokenFeedback = "Opening Google Play Store — tell me or search which app you'd like to install."
            )
        }

        val knownPkg = KNOWN_PACKAGES[trimmed.lowercase()]
        if (knownPkg != null) {
            val detailsMarket = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$knownPkg")
            ).apply {
                setPackage("com.android.vending")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!tryStart(detailsMarket)) {
                tryStart(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=$knownPkg")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                )
            }
        } else {
            openPlayStoreForQuery(trimmed)
        }

        val pretty = trimmed.replaceFirstChar { it.uppercase() }
        return ControlExecutionResult(
            handled = true,
            spokenFeedback = "Opening $pretty in Google Play Store — tap Install to download it."
        )
    }

    private fun openPlayStoreForQuery(query: String) {
        val encoded = Uri.encode(query)
        val marketSearch = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://search?q=$encoded&c=apps")
        ).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(marketSearch)) {
            val webPlay = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/search?q=$encoded&c=apps")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            tryStart(webPlay)
        }
    }

    private fun performWebSearch(query: String, alsoAnswerWithAi: Boolean): ControlExecutionResult {
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!tryStart(webSearchIntent)) {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            tryStart(browserIntent)
        }
        return ControlExecutionResult(
            handled = true,
            spokenFeedback = "Searching Google for $query.",
            followUpAiPrompt = if (alsoAnswerWithAi) {
                "In one short spoken sentence, answer: $query"
            } else {
                null
            }
        )
    }

    private fun toggleFlashlight(enable: Boolean): ControlExecutionResult {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull()
                ?: return ControlExecutionResult(true, "I couldn't find a flashlight on this device.")
            cm.setTorchMode(cameraId, enable)
            val stateWord = if (enable) "on" else "off"
            ControlExecutionResult(true, "Turned the flashlight $stateWord.")
        }.getOrElse {
            ControlExecutionResult(true, "I couldn't toggle the flashlight right now.")
        }
    }

    private fun openSettings(section: String): ControlExecutionResult {
        val action = when (section) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        tryStart(intent)
        val label = when (section) {
            "wifi" -> "Wi-Fi settings"
            "bluetooth" -> "Bluetooth settings"
            else -> "Settings"
        }
        return ControlExecutionResult(true, "Opening $label.")
    }

    private fun launchPackageOrWeb(packageName: String, fallbackUrl: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStart(launch)) return true
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStart(web)
    }

    private fun tryStart(intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun getInstalledApps(): List<InstalledAppEntry> {
        val now = System.currentTimeMillis()
        val existing = cachedApps
        if (existing != null && now - lastCacheTimeMs < 60_000L) {
            return existing
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val entries = resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isEmpty()) null else InstalledAppEntry(label.lowercase(), label, pkg)
        }.distinctBy { it.packageName }
        cachedApps = entries
        lastCacheTimeMs = now
        return entries
    }

    companion object {
        private val KNOWN_PACKAGES = mapOf(
            "youtube" to "com.google.android.youtube",
            "youtube music" to "com.google.android.apps.youtube.music",
            "whatsapp" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "telegram" to "org.telegram.messenger",
            "snapchat" to "com.snapchat.android",
            "spotify" to "com.spotify.music",
            "netflix" to "com.netflix.mediaclient",
            "facebook" to "com.facebook.katana",
            "twitter" to "com.twitter.android",
            "x" to "com.twitter.android",
            "discord" to "com.discord",
            "chatgpt" to "com.openai.chatgpt",
            "amazon" to "in.amazon.mShop.android.shopping",
            "flipkart" to "com.flipkart.android",
            "paytm" to "net.one97.paytm",
            "phonepe" to "com.phonepe.app",
            "google pay" to "com.google.android.apps.nbu.paisa.user",
            "gpay" to "com.google.android.apps.nbu.paisa.user",
            "swiggy" to "in.swiggy.android",
            "zomato" to "com.application.zomato",
            "canva" to "com.canva.editor",
            "truecaller" to "com.truecaller",
            "vlc" to "org.videolan.vlc"
        )
    }
}
