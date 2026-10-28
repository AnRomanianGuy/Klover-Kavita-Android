package com.romanianguy.klover.data.diagnostics

// the SHA-256 of the key Klover's own release builds are signed with (the same one the F-Droid recipe allows)
const val RELEASE_KEY = "65c8047734d1a9149c41ce95eb0d6d5a94c9e8bade2164e3e7866b674383186b"

private val UPDATERS = listOf(
    "org.fdroid.fdroid" to "F-Droid",
    "org.fdroid.basic" to "F-Droid",
    "com.machiav3lli.fdroid" to "Neo Store",
    "com.looker.droidify" to "Droid-ify",
    "dev.imranr.obtainium" to "Obtainium",
    "com.aurora.store" to "Aurora Store",
    "com.android.vending" to "Google Play",
    "com.sec.android.app.samsungapps" to "Galaxy Store",
)

private val SYSTEM_INSTALLERS = setOf(
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.samsung.android.packageinstaller",
    "com.miui.packageinstaller",
)

private fun updaterName(packageName: String?): String? =
    packageName?.let { name -> UPDATERS.firstOrNull { name == it.first || name.startsWith(it.first + ".") }?.second }

// how the app got onto the phone, in words. Only the names of well-known stores and updaters are given: another app's package
// name says what else is on the phone, so it is reported as "another app"
fun describeInstaller(installer: String?, initiator: String?): String {
    val store = updaterName(installer)
    val starter = updaterName(initiator)
    return when {
        store != null -> store
        installer in SYSTEM_INSTALLERS && starter != null -> "$starter, through the system installer"
        installer in SYSTEM_INSTALLERS -> "a downloaded file, opened with the system installer (unknown sources)"
        installer == "com.android.shell" -> "adb (a developer install)"
        installer.isNullOrBlank() -> "unknown (Android did not record it)"
        else -> "another app"
    }
}

// which key signed this build: Klover's release key, or something else (F-Droid signs builds it makes itself, and a debug
// build or a fork has its own key)
fun describeSigner(fingerprint: String?): String = when {
    fingerprint == null -> "unknown"
    fingerprint.equals(RELEASE_KEY, ignoreCase = true) -> "Klover's release key"
    else -> "a different key (${fingerprint.take(12)}...): a debug build, a fork, or a build made by a store"
}
