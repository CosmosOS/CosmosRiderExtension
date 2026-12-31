package com.cosmosos.rider.run

import com.cosmosos.rider.CosmosIcons
import com.cosmosos.rider.services.CosmosProjectService
import com.cosmosos.rider.util.KernelChoice
import com.cosmosos.rider.util.KernelProject
import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RunConfigurationBase
import com.intellij.execution.configurations.RunConfigurationOptions
import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.components.StoredProperty
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.dsl.builder.panel
import java.io.File
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent

class CosmosRunConfigurationType : ConfigurationTypeBase(
    ID,
    "Cosmos Kernel",
    "Run or debug a Cosmos kernel in QEMU",
    CosmosIcons.Cosmos
) {
    init {
        addFactory(CosmosRunConfigurationFactory(this))
    }

    val factory: ConfigurationFactory
        get() = configurationFactories.first()

    companion object {
        const val ID = "CosmosKernel"

        fun getInstance(): CosmosRunConfigurationType =
            ConfigurationTypeUtil.findConfigurationType(CosmosRunConfigurationType::class.java)
    }
}

class CosmosRunConfigurationFactory(type: CosmosRunConfigurationType) : ConfigurationFactory(type) {
    override fun getId() = CosmosRunConfigurationType.ID

    override fun createTemplateConfiguration(project: Project): RunConfiguration =
        CosmosRunConfiguration(project, this, "Cosmos Kernel")

    override fun getOptionsClass() = CosmosRunConfigurationOptions::class.java
}

class CosmosRunConfigurationOptions : RunConfigurationOptions() {
    // Empty means "the project's configured architecture".
    private val archProperty: StoredProperty<String?> = string("").provideDelegate(this, "arch")

    // Set together to name the kernel; empty means the first one found.
    private val projectDirProperty: StoredProperty<String?> = string("").provideDelegate(this, "projectDir")
    private val kernelNameProperty: StoredProperty<String?> = string("").provideDelegate(this, "kernelName")

    var arch: String
        get() = archProperty.getValue(this).orEmpty()
        set(value) = archProperty.setValue(this, value)

    var projectDir: String
        get() = projectDirProperty.getValue(this).orEmpty()
        set(value) = projectDirProperty.setValue(this, value)

    var kernelName: String
        get() = kernelNameProperty.getValue(this).orEmpty()
        set(value) = kernelNameProperty.setValue(this, value)
}

// A run profile that boots one kernel; the Debug runner accepts any of them.
interface CosmosKernelRunProfile : RunProfile {
    fun resolveKernelTarget(project: Project): KernelTarget
}

class CosmosRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) :
    RunConfigurationBase<CosmosRunConfigurationOptions>(project, factory, name), CosmosKernelRunProfile {

    override fun getOptions(): CosmosRunConfigurationOptions = super.getOptions() as CosmosRunConfigurationOptions

    var arch: String
        get() = options.arch
        set(value) {
            options.arch = value
        }

    var kernel: KernelChoice
        get() = KernelChoice(options.projectDir, options.kernelName)
        set(value) {
            options.projectDir = value.projectDir
            options.kernelName = value.kernelName
        }

    override fun resolveKernelTarget(project: Project): KernelTarget = CosmosLaunch.resolveTarget(project, this)

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> = CosmosRunConfigurationEditor(project)

    override fun checkConfiguration() {
        if (arch.isNotEmpty() && arch != "x64" && arch != "arm64") {
            throw RuntimeConfigurationError("Unknown architecture '$arch'")
        }
        CosmosLaunch.resolveTargetOrNull(project, this)
            ?: throw RuntimeConfigurationError(CosmosLaunch.notFoundMessage(this))
    }

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState =
        CosmosRunState(environment, this)
}

class CosmosRunConfigurationEditor(private val project: Project) : SettingsEditor<CosmosRunConfiguration>() {
    private val firstFound = CosmosProjectService.getInstance(project).getFirstProjectInfo()?.name
    private val kernelCombo = ComboBox<KernelChoice>().apply {
        renderer = SimpleListCellRenderer.create("", ::describe)
    }
    private val archCombo = ComboBox(arrayOf("", "x64", "arm64")).apply {
        renderer = SimpleListCellRenderer.create("Project default") { it.ifEmpty { "Project default" } }
    }

    private fun describe(kernel: KernelChoice): String {
        if (kernel.isFirstFound) return if (firstFound == null) "First found" else "First found ($firstFound)"
        val root = project.basePath?.let(::File)
        val dir = root?.let { File(kernel.projectDir).relativeToOrNull(it) }?.invariantSeparatorsPath ?: kernel.projectDir
        return if (dir.isEmpty()) kernel.kernelName else "${kernel.kernelName} ($dir)"
    }

    override fun resetEditorFrom(configuration: CosmosRunConfiguration) {
        val choices = KernelProject.choices(File(project.basePath.orEmpty()), configuration.kernel)
        kernelCombo.model = DefaultComboBoxModel(choices.toTypedArray())
        kernelCombo.selectedItem = configuration.kernel
        archCombo.selectedItem = configuration.arch
    }

    override fun applyEditorTo(configuration: CosmosRunConfiguration) {
        configuration.kernel = kernelCombo.selectedItem as? KernelChoice ?: KernelChoice.FIRST_FOUND
        configuration.arch = archCombo.selectedItem as? String ?: ""
    }

    override fun createEditor(): JComponent = panel {
        row("Kernel:") {
            cell(kernelCombo)
                .comment("The Cosmos menu and tool window follow the selected run configuration.")
        }
        row("Architecture:") {
            cell(archCombo)
                .comment("The kernel boots from output-&lt;arch&gt;; build it for that architecture first.")
        }
        row {
            comment("QEMU devices, memory and disks come from the Cosmos project properties.")
        }
    }
}
