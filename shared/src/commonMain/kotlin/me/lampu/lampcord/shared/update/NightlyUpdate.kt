package me.lampu.lampcord.shared.update

const val UPDATE_CHANNEL_STABLE = "stable"
const val UPDATE_CHANNEL_NIGHTLY = "nightly"

/** The short commit in a nightly version such as `1.0.8+d0f23f1`. */
fun nightlyBuildCommit(version: String): String? =
    version
        .substringAfter('+', "")
        .takeIf { commit -> commit.length >= 7 && commit.all { it in '0'..'9' || it in 'a'..'f' } }

/** An unset channel follows the kind of build that is running. */
fun followsNightlyUpdates(
    channel: String,
    currentVersion: String = APP_VERSION,
): Boolean =
    when (channel) {
        UPDATE_CHANNEL_NIGHTLY -> true
        UPDATE_CHANNEL_STABLE -> false
        else -> nightlyBuildCommit(currentVersion) != null
    }

data class NightlyCheck(
    val available: Boolean,
    val installedDigest: String,
)

/**
 * The nightly tag moves on every build, so the asset digest tells builds apart. A nightly
 * built from the running commit confirms the published digest as the installed one.
 */
fun checkNightly(
    currentVersion: String,
    targetCommit: String?,
    assetDigest: String?,
    installedDigest: String,
): NightlyCheck {
    val commit = nightlyBuildCommit(currentVersion)
    return when {
        assetDigest.isNullOrBlank() || normalizeDigest(assetDigest) == installedDigest ->
            NightlyCheck(false, installedDigest)

        commit != null && targetCommit?.startsWith(commit) == true ->
            NightlyCheck(false, normalizeDigest(assetDigest).orEmpty())

        else -> NightlyCheck(true, installedDigest)
    }
}
