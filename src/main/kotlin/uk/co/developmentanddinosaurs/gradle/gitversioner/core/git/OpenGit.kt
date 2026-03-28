package uk.co.developmentanddinosaurs.gradle.gitversioner.core.git

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.errors.RepositoryNotFoundException
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.util.FS
import java.io.File

/**
 * Opens a repository from the working tree or a `.git` directory.
 *
 * For a normal repository, `.git` is set explicitly so discovery does not walk up to an enclosing
 * repository (e.g. a Gradle TestKit project under another git checkout).
 *
 * Linked worktrees (`.git` a gitlink file) are not opened here; use [linkedWorkTreeRoot] and the
 * git CLI instead so a Java 11–compatible JGit release can be used.
 */
fun openGit(repositoryPath: File): Git {
    val dir = repositoryPath.canonicalFile
    return when {
        dir.isFile && dir.name == ".git" ->
            error(
                "openGit does not accept a worktree gitlink file; " +
                    "pass the work tree directory or use linked worktree handling",
            )
        dir.isDirectory && dir.name == ".git" -> openStandardDotGitDirectory(dir)
        else -> openFromWorkTreeRoot(dir)
    }
}

private fun openStandardDotGitDirectory(dotGitDirectory: File): Git {
    val gitDir = dotGitDirectory.canonicalFile
    val workTree = gitDir.parentFile.canonicalFile
    return Git(
        FileRepositoryBuilder()
            .setFS(FS.DETECTED)
            .setGitDir(gitDir)
            .setWorkTree(workTree)
            .build(),
    )
}

private fun openFromWorkTreeRoot(workTreeRoot: File): Git {
    val dotGit = File(workTreeRoot, ".git")
    return when {
        dotGit.isDirectory -> openStandardDotGitDirectory(dotGit)
        dotGit.isFile ->
            throw RepositoryNotFoundException(
                "Linked work tree at ${workTreeRoot.absolutePath}; " +
                    "use git on PATH (JGit cannot open this layout on Java 11).",
            )
        else ->
            throw RepositoryNotFoundException(
                "Could not find .git under ${workTreeRoot.absolutePath}",
            )
    }
}
