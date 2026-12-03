package com.example.guard.guard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.guard.R
import com.example.guard.data.Prefs
import com.example.guard.ui.PinActivity
import com.example.guard.vpn.Blocklist
import java.util.Locale

class GuardAccessibilityService : AccessibilityService() {

    private var lastTriggerElapsedMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!Prefs.isSetupComplete) return
        if (PinManager.isUnlocked()) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val root = rootInActiveWindow ?: return

        if (pkg in GuardRules.browserPackages) {
            if (checkBrowserUrlBar(root)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastTriggerElapsedMs >= 800L) {
                    lastTriggerElapsedMs = now
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
            return
        }

        if (!GuardRules.isWatchedPackage(pkg)) return

        val screenText = collectText(root).lowercase(Locale.US)
        if (screenText.isBlank()) return

        val appName = getString(R.string.app_name).lowercase(Locale.US)
        val hasAppName = screenText.contains(appName)

        val shouldBlock =
            GuardRules.alwaysGuardedKeywords.any { screenText.contains(it) } ||
            (hasAppName && GuardRules.appSpecificDangerKeywords.any { screenText.contains(it) })

        if (shouldBlock) {
            triggerGuard()
        }
    }

    private fun triggerGuard() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerElapsedMs < 800L) return
        lastTriggerElapsedMs = now

        performGlobalAction(GLOBAL_ACTION_HOME)
        val intent = Intent(this, PinActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
            putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_GUARD_UNLOCK)
        }
        // Delay slightly so Launcher's Home transition doesn't cover PinActivity
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                startActivity(intent)
            } catch (_: Exception) {
            }
        }, 180L)
    }

    private fun collectText(root: AccessibilityNodeInfo): String {
        val sb = StringBuilder(512)
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        stack.addLast(root to 0)
        var visited = 0

        while (stack.isNotEmpty() && visited < 200) {
            val (node, depth) = stack.removeLast()
            visited++

            node.text?.let { if (it.isNotBlank()) sb.append(it).append(' ') }
            node.contentDescription?.let { if (it.isNotBlank()) sb.append(it).append(' ') }

            if (depth < 14) {
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    stack.addLast(child to (depth + 1))
                }
            }
        }
        return sb.toString()
    }

    private fun checkBrowserUrlBar(root: AccessibilityNodeInfo): Boolean {
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        stack.addLast(root to 0)
        var visited = 0

        while (stack.isNotEmpty() && visited < 120) {
            val (node, depth) = stack.removeLast()
            visited++

            val viewId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val cls = node.className?.toString().orEmpty()
            val isUrlCandidate = cls.endsWith("EditText") ||
                viewId.contains("url") ||
                viewId.contains("location") ||
                viewId.contains("address")

            if (isUrlCandidate) {
                val raw = node.text?.toString()?.trim().orEmpty()
                if (raw.isNotEmpty() && !raw.contains(' ')) {
                    val host = extractHost(raw)
                    if (host != null && Blocklist.isBlocked(host)) {
                        return true
                    }
                }
            }

            if (depth < 10) {
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    stack.addLast(child to (depth + 1))
                }
            }
        }
        return false
    }

    private fun extractHost(rawUrl: String): String? {
        var s = rawUrl.lowercase(Locale.US).trim()
        val schemeIdx = s.indexOf("://")
        if (schemeIdx != -1) s = s.substring(schemeIdx + 3)
        val slashIdx = s.indexOf('/')
        if (slashIdx != -1) s = s.substring(0, slashIdx)
        val queryIdx = s.indexOf('?')
        if (queryIdx != -1) s = s.substring(0, queryIdx)
        val portIdx = s.indexOf(':')
        if (portIdx != -1) s = s.substring(0, portIdx)
        return if (s.contains('.') && s.length >= 4) s else null
    }

    override fun onInterrupt() {
        // No-op
    }
}
