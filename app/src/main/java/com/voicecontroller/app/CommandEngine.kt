package com.voicecontroller.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

data class ParsedCommand(
    val action: String,
    val target: String? = null,
    val rawText: String = ""
)

object CommandEngine {

    private val openPrefixes = listOf(
        "open app", "launch app", "start app",
        "fungua app", "open", "launch", "start",
        "fungua", "nipe", "washa"
    ).sortedByDescending { it.length }

    private val scrollDownPhrases = listOf(
        "scroll down", "scroll chini", "teremsha", "shusha", "scroll", "down"
    )

    private val scrollUpPhrases = listOf(
        "scroll up", "scroll juu", "panda juu", "pandisha", "up"
    )

    private val backPhrases = listOf(
        "go back", "rudi nyuma", "back", "rudi", "nyuma"
    )

    private val homePhrases = listOf(
        "go home", "nyumbani", "home"
    )

    fun parse(input: String): ParsedCommand {
        val cleaned = input.lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return ParsedCommand("unknown", null, input)

        for (prefix in openPrefixes) {
            if (cleaned == prefix) {
                return ParsedCommand("open_app", null, input)
            }
            if (cleaned.startsWith("$prefix ")) {
                val target = cleaned.removePrefix(prefix).trim()
                return ParsedCommand("open_app", target.ifEmpty { null }, input)
            }
        }

        if (scrollDownPhrases.any { cleaned.contains(it) }) {
            return ParsedCommand("scroll_down", null, input)
        }
        if (scrollUpPhrases.any { cleaned.contains(it) }) {
            return ParsedCommand("scroll_up", null, input)
        }
        if (backPhrases.any { cleaned.contains(it) }) {
            return ParsedCommand("back", null, input)
        }
        if (homePhrases.any { cleaned.contains(it) }) {
            return ParsedCommand("home", null, input)
        }

        return ParsedCommand("unknown", null, input)
    }

    fun openInstalledApp(context: Context, spokenName: String): Boolean {
        val pm = context.packageManager
        val normalizedQuery = normalizeAppName(spokenName)
        if (normalizedQuery.isEmpty()) return false

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        var bestPackage: String? = null
        var bestScore = 0

        for (info in resolveInfos) {
            val rawLabel: String = info.loadLabel(pm)?.toString().orEmpty()
            val normLabel: String = normalizeAppName(rawLabel)
            val pkgName: String = info.activityInfo?.packageName?.lowercase(Locale.ROOT).orEmpty()

            val score = when {
                normLabel.isEmpty() -> 0
                normLabel == normalizedQuery -> 100
                normLabel.contains(normalizedQuery) || normalizedQuery.contains(normLabel) -> 80
                pkgName.contains(normalizedQuery.replace(" ", "")) -> 60
                else -> similarityScore(normLabel, normalizedQuery)
            }

            if (score > bestScore && info.activityInfo?.packageName != null) {
                bestScore = score
                bestPackage = info.activityInfo.packageName
            }
        }

        val chosenPkg = if (bestScore >= 45) bestPackage else null ?: return false
        val launchIntent = pm.getLaunchIntentForPackage(chosenPkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false

        context.startActivity(launchIntent)
        return true
    }

    private fun normalizeAppName(name: String?): String {
        val safeName: String = name.orEmpty()
        return safeName.lowercase(Locale.ROOT)
            .replace("e football", "efootball")
            .replace("e-football", "efootball")
            .replace("tik tok", "tiktok")
            .replace("whatsap", "whatsapp")
            .replace(Regex("[^a-z0-9 ]"), "")
            .trim()
    }

    private fun similarityScore(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val setA: Set<Char> = a.toSet()
        val setB: Set<Char> = b.toSet()
        val intersection = setA.intersect(setB).size
        val union = setA.union(setB).size
        return if (union == 0) 0 else (intersection * 50) / union
    }
}
