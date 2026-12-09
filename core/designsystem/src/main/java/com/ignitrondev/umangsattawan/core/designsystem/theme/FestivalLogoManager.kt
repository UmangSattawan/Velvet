/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.umangsattawan.core.designsystem.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class IndianFestivalType(
    val displayName: String,
    @param:DrawableRes val markResId: Int,
    val launcherAliasSuffix: String,
) {
    NONE(
        displayName = "Default",
        markResId = R.drawable.ic_velvet_mark,
        launcherAliasSuffix = ".LauncherDefault",
    ),
    CHRISTMAS(
        displayName = "Christmas",
        markResId = R.drawable.ic_velvet_mark_christmas,
        launcherAliasSuffix = ".LauncherChristmas",
    ),
    DIWALI(
        displayName = "Diwali",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    HOLI(
        displayName = "Holi",
        markResId = R.drawable.ic_velvet_mark_holi,
        launcherAliasSuffix = ".LauncherHoli",
    ),
    NAVRATRI_DUSSEHRA(
        displayName = "Navratri & Dussehra",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    GANESH_CHATURTHI(
        displayName = "Ganesh Chaturthi",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    JANMASHTAMI(
        displayName = "Janmashtami",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    RAKSHA_BANDHAN(
        displayName = "Raksha Bandhan",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    EID(
        displayName = "Eid",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    MAKAR_SANKRANTI_PONGAL(
        displayName = "Makar Sankranti & Pongal",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    ONAM(
        displayName = "Onam",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    INDEPENDENCE_DAY(
        displayName = "Independence Day",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
    REPUBLIC_DAY(
        displayName = "Republic Day",
        markResId = R.drawable.ic_velvet_mark_diwali,
        launcherAliasSuffix = ".LauncherDiwali",
    ),
}

data class ScheduledFestival(
    val type: IndianFestivalType,
    val date: LocalDate,
)

/**
 * Automatic Indian Festival & Seasonal Logo Manager:
 * - Syncs movable lunar/solar Indian festival dates every year directly from Google Calendar's
 *   official public Indian Holidays iCal feed (`en.indian#holiday@group.v.calendar.google.com`).
 * - Activates the festive Velvet logo 15 days before a major Indian festival or Christmas and
 *   automatically reverts to the normal Velvet logo the day after the festival ends — zero app update required.
 */
object FestivalLogoManager {
    private const val PREFS_NAME = "velvet_festival_calendar_prefs"
    private const val KEY_CACHED_EVENTS = "cached_ical_events_v1"
    private const val KEY_LAST_SYNC_MS = "last_google_cal_sync_ms"
    private const val SYNC_TTL_MS = 3L * 24L * 60L * 60L * 1000L // Refresh every 3 days
    private const val PRE_FESTIVAL_WINDOW_DAYS = 16L // 15 full days prior + festival eve

    private const val GOOGLE_INDIAN_HOLIDAYS_ICAL_URL =
        "https://calendar.google.com/calendar/ical/en.indian%23holiday%40group.v.calendar.google.com/public/basic.ics"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _activeFestival = MutableStateFlow(resolveActiveFestival(LocalDate.now(), emptyList()))
    val activeFestival: StateFlow<IndianFestivalType> = _activeFestival.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedEvents = parseCachedEvents(prefs.getString(KEY_CACHED_EVENTS, null))
        val current = resolveActiveFestival(LocalDate.now(), cachedEvents)
        _activeFestival.value = current
        syncLauncherAliasIfNeeded(appContext, current)

        if (!initialized) {
            initialized = true
            val lastSync = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastSync >= SYNC_TTL_MS || cachedEvents.isEmpty()) {
                scope.launch {
                    val synced = fetchGoogleCalendarIndianHolidays()
                    if (synced.isNotEmpty()) {
                        prefs.edit()
                            .putString(KEY_CACHED_EVENTS, encodeCachedEvents(synced))
                            .putLong(KEY_LAST_SYNC_MS, nowMs)
                            .apply()
                        val updated = resolveActiveFestival(LocalDate.now(), synced)
                        _activeFestival.value = updated
                        syncLauncherAliasIfNeeded(appContext, updated)
                    }
                }
            }
        }
    }

    /**
     * Resolves which festival (if any) is active on [today].
     * A festival is active when `0 <= ChronoUnit.DAYS.between(today, festivalDate) <= 15` (15 days
     * prior up to the festival day itself). The moment `today.isAfter(festivalDate)` (e.g., Dec 26
     * after Dec 25 Christmas, or the day after Diwali/Holi), it returns [IndianFestivalType.NONE].
     */
    internal fun resolveActiveFestival(
        today: LocalDate,
        googleCalendarEvents: List<ScheduledFestival>,
    ): IndianFestivalType {
        val candidates = (googleCalendarEvents + builtInFestivalSchedule(today.year) + builtInFestivalSchedule(today.year + 1))
            .distinctBy { "${it.type.name}:${it.date}" }

        val activeMatches = candidates.mapNotNull { item ->
            val daysUntil = ChronoUnit.DAYS.between(today, item.date)
            if (daysUntil in 0..PRE_FESTIVAL_WINDOW_DAYS) {
                item to daysUntil
            } else {
                null
            }
        }
        return activeMatches
            .minByOrNull { it.second }
            ?.first
            ?.type
            ?: IndianFestivalType.NONE
    }

    /**
     * Dynamically updates the Android Home-Screen Launcher Icon alias (`LauncherDefault`,
     * `LauncherChristmas`, `LauncherDiwali`, `LauncherHoli`) when a festival window starts or ends.
     */
    fun syncLauncherAliasIfNeeded(context: Context, active: IndianFestivalType = _activeFestival.value) {
        runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val allAliases = listOf(
                ".LauncherDefault",
                ".LauncherChristmas",
                ".LauncherDiwali",
                ".LauncherHoli",
            )
            val targetSuffix = active.launcherAliasSuffix
            val targetComponent = ComponentName(pkg, "$pkg$targetSuffix")
            val currentTargetState = pm.getComponentEnabledSetting(targetComponent)
            val isTargetAlreadyEnabled = currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && targetSuffix == ".LauncherChristmas")

            if (isTargetAlreadyEnabled) return

            for (suffix in allAliases) {
                val component = ComponentName(pkg, "$pkg$suffix")
                val desiredState = if (suffix == targetSuffix) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                if (pm.getComponentEnabledSetting(component) != desiredState) {
                    pm.setComponentEnabledSetting(
                        component,
                        desiredState,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }

    private fun fetchGoogleCalendarIndianHolidays(): List<ScheduledFestival> = runCatching {
        val connection = (URL(GOOGLE_INDIAN_HOLIDAYS_ICAL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "VelvetMusic/1.0.5")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching emptyList()
            val text = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { it.readText() }
            parseIcsFestivalFeed(text)
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(emptyList())

    internal fun parseIcsFestivalFeed(icsContent: String): List<ScheduledFestival> {
        val results = mutableListOf<ScheduledFestival>()
        val dateFormatter = DateTimeFormatter.BASIC_ISO_DATE
        var inEvent = false
        var currentSummary: String? = null
        var currentDate: LocalDate? = null

        for (rawLine in icsContent.lineSequence()) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    currentSummary = null
                    currentDate = null
                }
                line == "END:VEVENT" -> {
                    if (inEvent && currentSummary != null && currentDate != null) {
                        matchFestivalType(currentSummary)?.let { festType ->
                            results += ScheduledFestival(type = festType, date = currentDate)
                        }
                    }
                    inEvent = false
                }
                inEvent && line.startsWith("SUMMARY") -> {
                    currentSummary = line.substringAfter(':', "").trim()
                }
                inEvent && line.startsWith("DTSTART") -> {
                    val rawDate = line.substringAfter(':', "").trim().take(8)
                    if (rawDate.length == 8 && rawDate.all { it.isDigit() }) {
                        currentDate = runCatching { LocalDate.parse(rawDate, dateFormatter) }.getOrNull()
                    }
                }
            }
        }
        return results
    }

    private fun matchFestivalType(summary: String): IndianFestivalType? {
        val s = summary.lowercase()
        return when {
            "diwali" in s || "deepavali" in s -> IndianFestivalType.DIWALI
            "holi" in s && "holika" !in s -> IndianFestivalType.HOLI
            "christmas" in s -> IndianFestivalType.CHRISTMAS
            "dussehra" in s || "vijaya dashami" in s || "sharad navratri" in s || "durga puja" in s -> IndianFestivalType.NAVRATRI_DUSSEHRA
            "ganesh chaturthi" in s || "vinayaka chaturthi" in s -> IndianFestivalType.GANESH_CHATURTHI
            "janmashtami" in s -> IndianFestivalType.JANMASHTAMI
            "raksha bandhan" in s || "rakhi" in s -> IndianFestivalType.RAKSHA_BANDHAN
            "id-ul-fitr" in s || "eid-ul-fitr" in s || "eid al-fitr" in s || "ramzan id" in s || "bakrid" in s || "id-ul-zuha" in s -> IndianFestivalType.EID
            "makar sankranti" in s || "pongal" in s -> IndianFestivalType.MAKAR_SANKRANTI_PONGAL
            "onam" in s -> IndianFestivalType.ONAM
            "independence day" in s -> IndianFestivalType.INDEPENDENCE_DAY
            "republic day" in s -> IndianFestivalType.REPUBLIC_DAY
            else -> null
        }
    }

    /**
     * Built-in multi-year Indian lunar & solar festival calendar fallback (2025–2030) so the
     * 15-day pre-festival activation and next-day revert work 100% offline before Google Calendar syncs.
     */
    private fun builtInFestivalSchedule(year: Int): List<ScheduledFestival> {
        val fixed = listOf(
            ScheduledFestival(IndianFestivalType.MAKAR_SANKRANTI_PONGAL, LocalDate.of(year, 1, 14)),
            ScheduledFestival(IndianFestivalType.REPUBLIC_DAY, LocalDate.of(year, 1, 26)),
            ScheduledFestival(IndianFestivalType.INDEPENDENCE_DAY, LocalDate.of(year, 8, 15)),
            ScheduledFestival(IndianFestivalType.CHRISTMAS, LocalDate.of(year, 12, 25)),
        )
        val lunar = when (year) {
            2025 -> listOf(
                ScheduledFestival(IndianFestivalType.HOLI, LocalDate.of(2025, 3, 14)),
                ScheduledFestival(IndianFestivalType.EID, LocalDate.of(2025, 3, 31)),
                ScheduledFestival(IndianFestivalType.RAKSHA_BANDHAN, LocalDate.of(2025, 8, 9)),
                ScheduledFestival(IndianFestivalType.JANMASHTAMI, LocalDate.of(2025, 8, 16)),
                ScheduledFestival(IndianFestivalType.GANESH_CHATURTHI, LocalDate.of(2025, 8, 27)),
                ScheduledFestival(IndianFestivalType.ONAM, LocalDate.of(2025, 9, 5)),
                ScheduledFestival(IndianFestivalType.NAVRATRI_DUSSEHRA, LocalDate.of(2025, 10, 2)),
                ScheduledFestival(IndianFestivalType.DIWALI, LocalDate.of(2025, 10, 20)),
            )
            2026 -> listOf(
                ScheduledFestival(IndianFestivalType.HOLI, LocalDate.of(2026, 3, 4)),
                ScheduledFestival(IndianFestivalType.EID, LocalDate.of(2026, 3, 20)),
                ScheduledFestival(IndianFestivalType.RAKSHA_BANDHAN, LocalDate.of(2026, 8, 28)),
                ScheduledFestival(IndianFestivalType.JANMASHTAMI, LocalDate.of(2026, 9, 4)),
                ScheduledFestival(IndianFestivalType.ONAM, LocalDate.of(2026, 8, 26)),
                ScheduledFestival(IndianFestivalType.GANESH_CHATURTHI, LocalDate.of(2026, 9, 14)),
                ScheduledFestival(IndianFestivalType.NAVRATRI_DUSSEHRA, LocalDate.of(2026, 10, 20)),
                ScheduledFestival(IndianFestivalType.DIWALI, LocalDate.of(2026, 11, 8)),
            )
            2027 -> listOf(
                ScheduledFestival(IndianFestivalType.EID, LocalDate.of(2027, 3, 10)),
                ScheduledFestival(IndianFestivalType.HOLI, LocalDate.of(2027, 3, 22)),
                ScheduledFestival(IndianFestivalType.RAKSHA_BANDHAN, LocalDate.of(2027, 8, 17)),
                ScheduledFestival(IndianFestivalType.JANMASHTAMI, LocalDate.of(2027, 8, 25)),
                ScheduledFestival(IndianFestivalType.GANESH_CHATURTHI, LocalDate.of(2027, 9, 4)),
                ScheduledFestival(IndianFestivalType.ONAM, LocalDate.of(2027, 9, 12)),
                ScheduledFestival(IndianFestivalType.NAVRATRI_DUSSEHRA, LocalDate.of(2027, 10, 9)),
                ScheduledFestival(IndianFestivalType.DIWALI, LocalDate.of(2027, 10, 29)),
            )
            2028 -> listOf(
                ScheduledFestival(IndianFestivalType.EID, LocalDate.of(2028, 2, 27)),
                ScheduledFestival(IndianFestivalType.HOLI, LocalDate.of(2028, 3, 11)),
                ScheduledFestival(IndianFestivalType.RAKSHA_BANDHAN, LocalDate.of(2028, 8, 5)),
                ScheduledFestival(IndianFestivalType.JANMASHTAMI, LocalDate.of(2028, 8, 13)),
                ScheduledFestival(IndianFestivalType.GANESH_CHATURTHI, LocalDate.of(2028, 8, 23)),
                ScheduledFestival(IndianFestivalType.ONAM, LocalDate.of(2028, 9, 1)),
                ScheduledFestival(IndianFestivalType.NAVRATRI_DUSSEHRA, LocalDate.of(2028, 9, 27)),
                ScheduledFestival(IndianFestivalType.DIWALI, LocalDate.of(2028, 10, 17)),
            )
            else -> emptyList()
        }
        return fixed + lunar
    }

    private fun encodeCachedEvents(events: List<ScheduledFestival>): String =
        events.joinToString(";") { "${it.type.name}|${it.date}" }

    private fun parseCachedEvents(raw: String?): List<ScheduledFestival> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size != 2) return@mapNotNull null
            val type = runCatching { IndianFestivalType.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: return@mapNotNull null
            ScheduledFestival(type, date)
        }
    }
}

/**
 * Returns the active Velvet logo drawable resource:
 * - Automatically displays the festive logo 15 days before any major Indian festival or Christmas.
 * - Automatically reverts to the standard Velvet mark the day after the festival ends.
 */
@Composable
@DrawableRes
fun rememberActiveVelvetMarkRes(): Int {
    val context = LocalContext.current
    LaunchedEffect(context) {
        FestivalLogoManager.initialize(context)
    }
    val festival by FestivalLogoManager.activeFestival.collectAsStateWithLifecycle()
    return festival.markResId
}
