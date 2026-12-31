package app.freesail.tv.install

import app.freesail.tv.data.Version

/** One file of an app this TV could install: a version's listed file, or its build for another processor (decision 0039). */
data class InstallFile(
    val versionId: String,
    val versionName: String?,
    /** The version code of the listing; [versionCode] is the file's own, which differs in some projects' builds. */
    val listedCode: Long,
    val versionCode: Long,
    /** "arm64-v8a" and so on, "universal", or null when nothing says. */
    val abi: String?,
    val url: String,
    val sha256: String,
    val size: Long?,
    val minSdk: Int?,
    val certSha256: String,
)

// The same names as splitAbi in backend/supabase/functions/_shared/builds.ts, most telling first.
private val ABI_NAMES = listOf(
    "universal" to Regex("universal|(?<![a-z])(?:all|any)[-_.]?abis?(?![a-z])", RegexOption.IGNORE_CASE),
    "arm64-v8a" to Regex("arm64|aarch64", RegexOption.IGNORE_CASE),
    "armeabi-v7a" to Regex("armeabi|arm(?:32)?[-_.]?v7a?|(?<![a-z0-9])(?:arm32|arm|v7a)(?![a-z0-9])", RegexOption.IGNORE_CASE),
    "x86_64" to Regex("x86[-_.]64|x64", RegexOption.IGNORE_CASE),
    "x86" to Regex("x86|i686", RegexOption.IGNORE_CASE),
)

/** The processor the file name of [url] speaks of, or null. */
fun abiOf(url: String): String? {
    val file = url.substringBefore('?').substringAfterLast('/')
    return ABI_NAMES.firstOrNull { (_, name) -> name.containsMatchIn(file) }?.first
}

/** The version's listed file first, then its other builds. */
fun filesOf(v: Version): List<InstallFile> = listOf(
    InstallFile(v.id, v.versionName, v.versionCode, v.versionCode, abiOf(v.apkUrl), v.apkUrl, v.fileSha256, v.fileSize, v.minSdk, v.certSha256),
) + v.builds.map { b ->
    InstallFile(v.id, v.versionName, v.versionCode, b.versionCode, b.abi, b.apkUrl, b.fileSha256, b.fileSize, b.minSdk, b.certSha256)
}

/** Can a TV with these processors ([abis], best first) and this Android install the file? */
fun InstallFile.runsOn(abis: List<String>, sdk: Int): Boolean =
    (minSdk ?: 0) <= sdk && (abi == null || abi == "universal" || abi in abis)

/**
 * The file to install when nobody chose one: the listed one, unless this TV can't run it. Then the build for the
 * TV's best processor, or the universal one. With none of them, the listed one: Android says why it doesn't fit.
 */
fun bestFile(v: Version, abis: List<String>, sdk: Int): InstallFile {
    val files = filesOf(v)
    val listed = files.first()
    if (listed.runsOn(abis, sdk)) return listed
    val fits = files.filter { it.runsOn(abis, sdk) }
    return abis.firstNotNullOfOrNull { abi -> fits.firstOrNull { it.abi == abi } } ?: fits.firstOrNull() ?: listed
}

/**
 * Builds of one version can have different version codes. Without this, a TV with a build whose code is lower than
 * the listing's would be offered the same version as an update forever. Remembered when FreeSail installs such a build.
 */
class BuildCodes(private val read: (String) -> String?, private val write: (String, String?) -> Unit) {
    fun installing(packageName: String, file: InstallFile) =
        write(packageName, if (file.versionCode == file.listedCode) null else "${file.versionCode}:${file.listedCode}")

    /** [info] with the listing's version code, if it is a build FreeSail installed. */
    fun asListed(packageName: String, info: InstalledInfo): InstalledInfo {
        val (own, listed) = read(packageName)?.split(':')?.mapNotNull(String::toLongOrNull)?.takeIf { it.size == 2 } ?: return info
        return if (catalogVersionCode(info.versionCode) == own) info.copy(versionCode = listed) else info
    }
}
