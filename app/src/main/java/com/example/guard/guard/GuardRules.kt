package com.example.guard.guard

/**
 * Configurable OEM package names and multilingual danger keywords for GuardAccessibilityService.
 */
object GuardRules {
    val watchedPackages = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.oplus.appdetail",
        "com.huawei.systemmanager",
        "com.android.vending"
    )

    // Package prefixes for OEMs like Oplus/Realme/Xiaomi
    val watchedPackagePrefixes = listOf(
        "com.oplus.",
        "com.coloros.",
        "com.miui.",
        "com.samsung.android.settings"
    )

    // Protected screens guarded regardless of whether the app name appears
    val alwaysGuardedKeywords = listOf(
        // English
        "private dns", "vpn", "device admin", "device management", "developer options",
        "date & time", "date and time",
        // French
        "dns privé", "réseau privé virtuel", "administrateur de l'appareil",
        "applications d'administration", "options pour les développeurs",
        "date et heure",
        // Arabic
        "dns خاص", "نظام أسماء النطاقات الخاص", "شبكة افتراضية",
        "مشرف الجهاز", "مسؤولو الجهاز", "خيارات المطور",
        "التاريخ والوقت"
    )

    // Danger keywords guarded when the app name ("guard") is also present on screen
    val appSpecificDangerKeywords = listOf(
        // English
        "uninstall", "deactivate", "force stop", "clear data", "clear storage",
        "disable", "remove", "accessibility", "app info",
        // French
        "désinstaller", "désactiver", "forcer l'arrêt", "effacer les données",
        "effacer l'espace de stockage", "supprimer", "accessibilité", "informations sur l'application",
        // Arabic
        "إلغاء التثبيت", "إلغاء التنشيط", "فرض الإيقاف", "مسح البيانات",
        "مسح التخزين", "تعطيل", "إزالة", "إمكانية الوصول", "معلومات التطبيق"
    )

    fun isWatchedPackage(pkg: String): Boolean {
        if (pkg in watchedPackages) return true
        return watchedPackagePrefixes.any { pkg.startsWith(it) }
    }

    val browserPackages = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "org.mozilla.firefox",
        "org.mozilla.focus",
        "com.sec.android.app.sbrowser",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.duckduckgo.mobile.android"
    )
}
