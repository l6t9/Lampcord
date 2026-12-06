package me.lampu.lampcord.shared.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubAsset(
    val name: String,
    val state: String = "",
    val size: Long = 0,
    val digest: String? = null,
    @SerialName("browser_download_url") val downloadUrl: String,
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("target_commitish") val targetCommitish: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
) {
    val version: String get() = tagName.removePrefix("v")
    val isRollingNightly: Boolean get() = tagName == "nightly"
    val isNumericNightly: Boolean get() = tagName != "nightly" && "nightly." in tagName
}

internal fun List<GitHubRelease>.latestNightlyFor(target: UpdateTarget): GitHubRelease? =
    asSequence()
        .filter { !it.draft && it.prerelease }
        .filter { release -> release.assets.any { target.matches(it) } }
        .mapNotNull { release ->
            SemanticVersion.parse(release.version)?.let { version -> release to version }
        }
        .maxByOrNull { (_, version) -> version }
        ?.first

fun GitHubRelease.bestAsset(target: UpdateTarget): GitHubAsset? {
    val candidates = assets.filter { target.matches(it) }
    if (candidates.isEmpty()) return null
    val installers = target.installerExtension
        ?.let { suffix -> candidates.filter { it.name.endsWith(suffix, ignoreCase = true) } }
        .orEmpty()
    return (installers.ifEmpty { candidates }).maxByOrNull { asset ->
        assetVersion(asset, target)?.let(SemanticVersion::parse)
            ?: SemanticVersion.parse(version)
            ?: SemanticVersion(0, 0, 0, emptyList())
    }
}

fun GitHubRelease.offeredVersion(asset: GitHubAsset, target: UpdateTarget): String =
    version.takeIf { SemanticVersion.parse(it) != null }
        ?: assetVersion(asset, target)
        ?: version

fun GitHubRelease.assetVersion(asset: GitHubAsset, target: UpdateTarget): String? {
    val name = asset.name
    val start = name.lastIndexOf("lampcord-")
    if (start < 0) return null
    var tail = name.substring(start + "lampcord-".length)
    if (tail.endsWith(target.extension, ignoreCase = true)) {
        tail = tail.dropLast(target.extension.length)
    }
    return VERSION_IN_NAME.find(tail)?.groupValues?.get(1)
}

private val VERSION_IN_NAME = Regex("""(\d+\.\d+\.\d+(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z.-]+)?)""")

private const val CHANGELOG_HEADING = "### what's new"

private fun String.markdownSection(heading: String): String? {
    val lines = lineSequence().toList()
    val start = lines.indexOfFirst { it.trim().equals(heading, ignoreCase = true) }
    if (start < 0) return null
    val rest = lines.drop(start + 1)
    val end = rest.indexOfFirst { it.startsWith("##") }
    return (if (end >= 0) rest.take(end) else rest)
        .joinToString("\n")
        .trim()
}

fun GitHubRelease.releaseNotes(): String {
    val body = body.orEmpty()
    val section = body.markdownSection(CHANGELOG_HEADING)
    if (section != null) return section.ifBlank { "No user-facing changes since the last nightly." }
    return body
        .lineSequence()
        .filterNot { it.trimStart().startsWith("Automated ") }
        .joinToString("\n")
        .trim()
}

enum class UpdateTarget(val assetInfix: String?, val extension: String, val installerExtension: String? = null) {
    ANDROID("android", "apk"),
    LINUX("desktop-linux-x64", "AppImage"),
    WINDOWS("desktop-windows-x64", "zip", "-setup.exe"),
    MACOS_ARM64("desktop-macos-arm64", "dmg"),
    MACOS_X64("desktop-macos-x64", "dmg");

    fun matches(asset: GitHubAsset): Boolean {
        if (!matchesExtension(asset)) return false
        return matchesName(asset)
    }

    fun matchesName(asset: GitHubAsset): Boolean {
        val infix = assetInfix ?: return false
        if (asset.state != "uploaded") return false
        if (BLOCKED_MARKERS.any { asset.name.contains(it, ignoreCase = true) }) return false
        return asset.name.contains(infix, ignoreCase = true)
    }

    fun matchesExtension(asset: GitHubAsset): Boolean {
        if (assetInfix == null) return false
        if (BLOCKED_MARKERS.any { asset.name.contains(it, ignoreCase = true) }) return false
        return asset.name.endsWith(extension, ignoreCase = true) ||
            installerExtension?.let { asset.name.endsWith(it, ignoreCase = true) } == true
    }

    private companion object {
        val BLOCKED_MARKERS = listOf("debug", "unsigned", "unaligned", "test", "benchmark", "source", "symbols")
    }
}

enum class UpdateChannel {
    STABLE,
    NIGHTLY;

    val isPrerelease: Boolean get() = this == NIGHTLY
}
