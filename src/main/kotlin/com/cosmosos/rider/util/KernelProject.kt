package com.cosmosos.rider.util

import java.io.File

/**
 * The kernel a run configuration names: its project file's directory, with
 * forward slashes, and its name. Both are empty for the first kernel found.
 */
data class KernelChoice(val projectDir: String, val kernelName: String) {
    val isFirstFound: Boolean get() = projectDir.isEmpty() || kernelName.isEmpty()

    /** The project file this names, or null when it is gone. */
    fun projectFile(): File? = if (isFirstFound) null else KernelProject.named(File(projectDir), kernelName)

    companion object {
        val FIRST_FOUND = KernelChoice("", "")

        fun of(projectFile: File) = KernelChoice(projectFile.parentFile.invariantSeparatorsPath, projectFile.nameWithoutExtension)
    }
}

/** Finds Cosmos kernel projects on disk. */
object KernelProject {
    private const val MAX_SEARCH_DEPTH = 3

    // The project files a kernel can have, in the order `cosmos build`
    // searches a directory: C#, then Visual Basic.
    val projectExtensions = KernelLanguage.entries.map { it.projectExtension }

    fun isProjectFile(file: File): Boolean = file.isFile && projectExtensions.any { file.name.endsWith(it) }

    /** The project file called [name] in [dir], the C# one before the Visual Basic one, or null. */
    fun named(dir: File, name: String): File? =
        projectExtensions.map { File(dir, name + it) }.firstOrNull { it.isFile }

    /** The project files under [dir], in the order the tree is walked: a directory's entries by name. */
    fun findProjectFiles(dir: File, depth: Int = 0): List<File> {
        if (depth > MAX_SEARCH_DEPTH) return emptyList()
        val results = mutableListOf<File>()
        val entries = try {
            dir.listFiles() ?: return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        val sorted = entries.sortedBy { it.name }
        // Where a directory holds both, its C# projects come ahead of its
        // Visual Basic ones: `cosmos build` takes the C# one.
        val projects = sorted.filter(::isProjectFile)
            .sortedBy { file -> projectExtensions.indexOfFirst { file.name.endsWith(it) } }
            .iterator()
        for (entry in sorted) {
            if (isProjectFile(entry)) {
                results += projects.next()
            } else if (entry.isDirectory &&
                !entry.name.startsWith(".") &&
                entry.name != "node_modules" &&
                entry.name != "bin" &&
                entry.name != "obj"
            ) {
                results += findProjectFiles(entry, depth + 1)
            }
        }
        return results
    }

    /** True when the project file references the Cosmos SDK or kernel packages. */
    fun isCosmosProject(projectFile: File): Boolean {
        return try {
            val content = projectFile.readText()
            content.contains("Cosmos.Sdk") || content.contains("Cosmos.Kernel")
        } catch (_: Exception) {
            false
        }
    }

    /** The first Cosmos kernel project under [root], or null. */
    fun find(root: File): File? = findProjectFiles(root).firstOrNull(::isCosmosProject)

    /**
     * What a run configuration under [root] can choose from: the first kernel
     * found, then each kernel. [current] stays in the list when its project
     * is gone, so that opening the editor does not change the configuration.
     */
    fun choices(root: File, current: KernelChoice): List<KernelChoice> =
        (listOf(KernelChoice.FIRST_FOUND) + findProjectFiles(root).filter(::isCosmosProject).map(KernelChoice::of) + current)
            .distinct()
}
