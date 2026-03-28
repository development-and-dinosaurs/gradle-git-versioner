package uk.co.developmentanddinosaurs.gradle.gitversioner.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.eclipse.jgit.api.Git
import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.Versioner
import uk.co.developmentanddinosaurs.gradle.gitversioner.core.version.VersionerConfig
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.io.readBytes

class VersionerWorktreeSpec : StringSpec({

    val mainDir = File("build/tmp/integrationTest/worktree-main")
    val worktreeDir = File("build/tmp/integrationTest/worktree-linked")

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
        mainDir.deleteRecursively()
        worktreeDir.deleteRecursively()
        mainDir.mkdirs()
        Git.init().setDirectory(mainDir).call()
        val mainGit = Git.open(File(mainDir, ".git"))
        mainGit.commit().setSign(false).setAllowEmpty(true).setMessage("init").call()
        runGit(mainDir, "worktree", "add", "-b", "wt-test", worktreeDir.absolutePath)
    }

    afterTest {
        if (mainDir.exists() && worktreeDir.exists()) {
            runGit(mainDir, "worktree", "remove", "--force", worktreeDir.absolutePath)
        }
        mainDir.deleteRecursively()
        worktreeDir.deleteRecursively()
    }

    "Calculates version when project directory is a git worktree" {
        val workGit = Git.open(worktreeDir)
        workGit.commit().setSign(false).setAllowEmpty(true).setMessage("[patch] from worktree").call()

        val version = calculateVersion(worktreeDir)

        version.patch shouldBe 1
        version.commit shouldBe 0
        version.branch shouldBe "wt-test"
        version.hash shouldBe workGit.repository.findRef("HEAD").objectId.name
    }
})
