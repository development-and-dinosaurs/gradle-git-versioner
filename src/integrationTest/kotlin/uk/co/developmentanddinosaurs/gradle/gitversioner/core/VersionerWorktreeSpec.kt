package uk.co.developmentanddinosaurs.gradle.gitversioner.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.Versioner
import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.VersionerConfig
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.io.readBytes

class VersionerWorktreeSpec : StringSpec({

    lateinit var mainDir: File
    lateinit var worktreeDir: File

    fun runGit(
        workingDir: File,
        vararg args: String,
    ) {
        val command = listOf("git", *args)
        val process =
            ProcessBuilder(command)
                .directory(workingDir)
                .redirectErrorStream(true)
                .start()
        val output = String(process.inputStream.readBytes(), StandardCharsets.UTF_8)
        val exit = process.waitFor()
        check(exit == 0) {
            "git ${command.joinToString(" ")} failed with exit $exit: $output"
        }
    }

    fun runGitCapture(
        workingDir: File,
        vararg args: String,
    ): String {
        val command = listOf("git", *args)
        val process =
            ProcessBuilder(command)
                .directory(workingDir)
                .redirectErrorStream(true)
                .start()
        val output = String(process.inputStream.readBytes(), StandardCharsets.UTF_8)
        val exit = process.waitFor()
        check(exit == 0) {
            "git ${command.joinToString(" ")} failed with exit $exit: $output"
        }
        return output.trim()
    }

    fun calculateVersion(projectDir: File) =
        Versioner(projectDir).version(
            object : VersionerConfig {
                override val startFromMajor = 0
                override val startFromMinor = 0
                override val startFromPatch = 0
                override val matchMajor = "[major]"
                override val matchMinor = "[minor]"
                override val matchPatch = "[patch]"
                override val pattern = ""
            },
        )

    beforeTest {
        val base = File("build/tmp/integrationTest").canonicalFile
        val id = UUID.randomUUID().toString()
        mainDir = File(base, "worktree-main-$id")
        worktreeDir = File(base, "worktree-linked-$id")
        mainDir.deleteRecursively()
        worktreeDir.deleteRecursively()
        mainDir.mkdirs()
        runGit(mainDir, "init")
        runGit(mainDir, "config", "user.email", "integration@test.local")
        runGit(mainDir, "config", "user.name", "Integration Test")
        runGit(mainDir, "commit", "--allow-empty", "-m", "init", "--no-gpg-sign")
        runGit(mainDir, "worktree", "add", "-b", "wt-test", worktreeDir.absolutePath)
    }

    afterTest {
        try {
            if (mainDir.exists() && worktreeDir.exists()) {
                runGit(mainDir, "worktree", "remove", "--force", worktreeDir.absolutePath)
            }
        } catch (_: Exception) {
            // best-effort cleanup
        }
        mainDir.deleteRecursively()
        worktreeDir.deleteRecursively()
    }

    "Calculates version when project directory is a git worktree" {
        runGit(worktreeDir, "commit", "--allow-empty", "-m", "[patch] from worktree", "--no-gpg-sign")

        val version = calculateVersion(worktreeDir)
        val head = runGitCapture(worktreeDir, "rev-parse", "HEAD")

        version.patch shouldBe 1
        version.commit shouldBe 0
        version.branch shouldBe "wt-test"
        version.hash shouldBe head
    }
    "Calculates version when given worktree .git gitlink path (Gradle project layout)" {
        runGit(worktreeDir, "commit", "--allow-empty", "-m", "[minor] from worktree", "--no-gpg-sign")

        val gitlink = File(worktreeDir, ".git")
        val version = calculateVersion(gitlink)
        val head = runGitCapture(worktreeDir, "rev-parse", "HEAD")

        version.minor shouldBe 1
        version.commit shouldBe 0
        version.branch shouldBe "wt-test"
        version.hash shouldBe head
    }
})
