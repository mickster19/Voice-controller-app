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
        val cleaned: String = input.lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return ParsedCommand("unknown", null, input)

        for (prefix in openPrefixes) {
            if (cleaned == prefix) {
                return ParsedCommand("open_app", null, input)
            }
            if (cleaned.startsWith("$prefix ")) {
                val target: String = cleaned.removePrefix(prefix).trim()
                return ParsedCommand("open_app", if (target.isEmpty()) null else target, input)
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
        val pm: PackageManager = context.packageManager
        val normalizedQuery: String = normalizeAppName(spokenName)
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
            val pkgCandidate: String? = info.activityInfo?.packageName
            if (pkgCandidate == null) continue

            val labelObj: CharSequence? = info.loadLabel(pm)
            val normLabel: String = normalizeAppName(labelObj?.toString())
            val pkgLower: String = pkgCandidate.lowercase(Locale.ROOT)

            val score: Int = when {
                normLabel.isEmpty() -> 0
                normLabel == normalizedQuery -> 100
                normLabel.contains(normalizedQuery) || normalizedQuery.contains(normLabel) -> 80
                pkgLower.contains(normalizedQuery.replace(" ", "")) -> 60
                else -> similarityScore(normLabel, normalizedQuery)
            }

            if (score > bestScore) {
                bestScore = score
                bestPackage = pkgCandidate
            }
        }

        val chosenPkg: String = if (bestScore >= 45 && bestPackage != null) bestPackage else return false
        val launchIntent: Intent = pm.getLaunchIntentForPackage(chosenPkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false

        context.startActivity(launchIntent)
        return true
    }

    private fun normalizeAppName(name: String?): String {
        val base: String = name ?: ""
        val lower: String = base.lowercase(Locale.ROOT)
        val step1: String = lower.replace("e football", "efootball")
        val step2: String = step1.replace("e-football", "efootball")
        val step3: String = step2.replace("tik tok", "tiktok")
        val step4: String = step3.replace("whatsap", "whatsapp")
        val step5: String = step4.replace(Regex("[^a-z0-9 ]"), "")
        return step5.trim()
    }

    private fun similarityScore(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val setA: Set<Char> = a.toSet()
        val setB: Set<Char> = b.toSet()
        val intersectionCount: Int = setA.intersect(setB).size
        val unionCount: Int = setA.union(setB).size
        return if (unionCount == 0) 0 else (intersectionCount * 50) / unionCount
    }
}
