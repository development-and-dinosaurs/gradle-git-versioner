package uk.co.developmentanddinosaurs.gradle.gitversioner.core.git

import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.Version
import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.VersionerConfig
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.io.readBytes

/**
 * If [path] is a linked git worktree (`.git` is a gitlink file), returns the work tree root; otherwise null.
 *
 * JGit 6 (Java 11–compatible) does not fully support linked worktrees (refs/objects live under `commondir`).
 * Callers use the git CLI for reads/writes in that case.
 */
internal fun linkedWorkTreeRoot(path: File): File? {
    val root = path.canonicalFile
    val workTree =
        if (root.isFile && root.name == ".git") {
            root.parentFile
        } else {
            root
        }
    return if (File(workTree, ".git").isFile) workTree else null
}

internal fun versionUsingGitCli(
    workTree: File,
    config: VersionerConfig,
): Version {
    val hash = gitRun(workTree, listOf("rev-parse", "HEAD"))
    val branch = gitRun(workTree, listOf("rev-parse", "--abbrev-ref", "HEAD"))
    var major = config.startFromMajor
    var minor = config.startFromMinor
    var patch = config.startFromPatch
    var commit = 0
    for (message in gitLogMessagesOldestFirst(workTree)) {
        when {
            message.contains(config.matchMajor) -> {
                major++
                minor = 0
                patch = 0
                commit = 0
            }
            message.contains(config.matchMinor) -> {
                minor++
                patch = 0
                commit = 0
            }
            message.contains(config.matchPatch) -> {
                patch++
                commit = 0
            }
            else -> commit++
        }
    }
    return Version(major, minor, patch, commit, branch, hash)
}

private fun gitLogMessagesOldestFirst(workTree: File): List<String> {
    val out =
        gitRunBytes(
            workTree,
            listOf("log", "--reverse", "-z", "--pretty=format:%B"),
        )
    if (out.isEmpty()) {
        return emptyList()
    }
    return out.toString(StandardCharsets.UTF_8)
        .split('\u0000')
        .filter { it.isNotEmpty() }
}

private fun gitRun(
    workTree: File,
    args: List<String>,
): String {
    val text = gitRunBytes(workTree, args).toString(StandardCharsets.UTF_8).trim()
    if (text.isEmpty()) {
        error("git ${args.joinToString(" ")} produced no output in ${workTree.absolutePath}")
    }
    return text
}

internal fun lastCommitMessageForCli(workTree: File): String = gitRun(workTree, listOf("log", "-1", "--pretty=format:%B"))

internal fun tagWithGitCli(
    workTree: File,
    tagName: String,
    message: String?,
) {
    val args = mutableListOf("tag")
    if (message != null) {
        args.add("-m")
        args.add(message)
    }
    args.add(tagName)
    gitRunBytes(workTree, args)
}

internal fun pushTagWithGitCli(
    workTree: File,
    tagName: String,
) {
    gitRunBytes(workTree, listOf("push", "origin", tagName))
}

private fun gitRunBytes(
    workTree: File,
    args: List<String>,
): ByteArray {
    val command = listOf("git", "-C", workTree.absolutePath) + args
    val process =
        ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
    val output = process.inputStream.readBytes()
    val exit = process.waitFor()
    check(exit == 0) {
        "git ${command.joinToString(" ")} failed with exit $exit: ${
            String(output, StandardCharsets.UTF_8)
        }"
    }
    return output
}
