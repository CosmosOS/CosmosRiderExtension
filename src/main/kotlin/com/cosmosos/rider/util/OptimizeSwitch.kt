package com.cosmosos.rider.util

// Whether Debug builds of the kernel are optimized: the CosmosOptimize property
// of the project file, on unless the file turns it off.
//
// Off is written with a Debug condition on the element, so a Release build stays
// optimized. It is read back under any condition, on the element or on its group:
// the Cosmos docs put it in a PropertyGroup of the Debug configuration.
object OptimizeSwitch {
    private const val DEBUG_OFF = "<CosmosOptimize Condition=\"'\$(Configuration)' == 'Debug'\">false</CosmosOptimize>"

    fun read(content: String): Boolean = !element("false").containsMatchIn(content)

    fun write(content: String, optimize: Boolean): String {
        // Every save of the dialog comes through here: a file that already says so keeps its form.
        if (read(content) == optimize) return content
        if (optimize) return remove(content, "false")

        // An explicit "true" further down would win over the element added here.
        val cleared = remove(content, "[^<]*")
        val group = Regex("<PropertyGroup[^>]*>").find(cleared) ?: return cleared
        val newline = if (cleared.contains("\r\n")) "\r\n" else "\n"
        return cleared.replaceRange(group.range, "${group.value}$newline    $DEBUG_OFF")
    }

    // The property with any attributes, holding the given value.
    private fun element(value: String, before: String = "", after: String = "") =
        Regex("$before<CosmosOptimize(?:\\s[^>]*)?>\\s*$value\\s*</CosmosOptimize>$after", RegexOption.IGNORE_CASE)

    // Removes the elements, along with the line each one sat on.
    private fun remove(content: String, value: String): String =
        element(value).replace(element(value, "\\r?\\n[ \\t]*", "[ \\t]*(?=\\r?\\n)").replace(content, ""), "")
}
