package com.cosmosos.rider

import com.cosmosos.rider.util.OptimizeSwitch
import com.cosmosos.rider.util.ProjectConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OptimizeSwitchTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val debugOff = "<CosmosOptimize Condition=\"'\$(Configuration)' == 'Debug'\">false</CosmosOptimize>"

    private fun project(vararg properties: String) =
        (listOf("<Project Sdk=\"Cosmos.Sdk/3.0.111\">", "  <PropertyGroup>", "    <OutputType>Exe</OutputType>") +
            properties.map { "    $it" } + listOf("  </PropertyGroup>", "</Project>", "")).joinToString("\n")

    @Test
    fun offIsWrittenForDebugOnlyAndOnAgainLeavesTheFileAsItWas() {
        for (before in listOf(project(), project().replace("\n", "\r\n"))) {
            val off = OptimizeSwitch.write(before, false)
            assertTrue(off.contains("    $debugOff"))
            assertFalse(OptimizeSwitch.read(off))
            assertEquals(before.contains("\r\n"), off.contains("\r\n"))
            assertEquals(before, OptimizeSwitch.write(off, true))
        }
    }

    @Test
    fun theFormsWrittenByHandAreReadAndKept() {
        val inGroup = project().replace(
            "</Project>",
            "  <PropertyGroup Condition=\"'\$(Configuration)' == 'Debug'\">\n    <CosmosOptimize>false</CosmosOptimize>\n  </PropertyGroup>\n</Project>"
        )
        for (byHand in listOf(inGroup, project("<CosmosOptimize>false</CosmosOptimize>"), project("<CosmosOptimize> False </CosmosOptimize>"))) {
            assertFalse(OptimizeSwitch.read(byHand))
            assertEquals(byHand, OptimizeSwitch.write(byHand, false))
            assertFalse(OptimizeSwitch.write(byHand, true).contains("CosmosOptimize"))
        }
    }

    @Test
    fun anExplicitTrueDoesNotWinOverOff() {
        val on = project("<CosmosOptimize>true</CosmosOptimize>")
        assertTrue(OptimizeSwitch.read(on))
        assertEquals(on, OptimizeSwitch.write(on, true))
        assertEquals(OptimizeSwitch.write(project(), false), OptimizeSwitch.write(on, false))
    }

    @Test
    fun theSettingGoesThroughTheProjectFile() {
        val csproj = File(tmp.newFolder(), "K.csproj").apply { writeText(project("<TargetFramework>net10.0</TargetFramework>")) }
        val props = ProjectConfig.parseProjectProperties(csproj.path)
        assertTrue(props.optimizeDebug)
        // Saved twice, as each OK of the dialog does.
        repeat(2) { ProjectConfig.saveProjectProperties(csproj.path, props.copy(optimizeDebug = false)) }
        assertEquals(1, Regex(Regex.escape(debugOff)).findAll(csproj.readText()).count())
        assertFalse(ProjectConfig.parseProjectProperties(csproj.path).optimizeDebug)
        ProjectConfig.saveProjectProperties(csproj.path, props)
        assertFalse(csproj.readText().contains("CosmosOptimize"))
    }
}
