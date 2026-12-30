package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.ai.KoogAiClient
import com.github.ckgod.markdownconverter.convert.Conversion
import com.github.ckgod.markdownconverter.convert.ConversionProgress
import com.github.ckgod.markdownconverter.convert.ConversionRequest
import com.github.ckgod.markdownconverter.convert.WritersideConverter
import com.github.ckgod.markdownconverter.settings.ConverterConfigurable
import com.github.ckgod.markdownconverter.settings.ConverterSettings
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.Service
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs conversions in a scope that ends with the project. */
@Service(Service.Level.PROJECT)
class ConversionService(private val project: Project, private val scope: CoroutineScope) {
    fun launch(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(Dispatchers.EDT, block = block)

    /** Opens the settings first if no provider is set up. Returns `null` if it still isn't afterward. */
    suspend fun convert(source: String, onProgress: (ConversionProgress) -> Unit = {}): Conversion? {
        val settings = ConverterSettings.getInstance()
        val connection = settings.connection() ?: run {
            withContext(Dispatchers.EDT) { openSettings() }
            settings.connection() ?: return null
        }
        val request = ConversionRequest(source, settings.language, settings.semanticMarkup)
        return withContext(Dispatchers.Default) {
            WritersideConverter(KoogAiClient(connection)).convert(request, onProgress)
        }
    }

    fun openSettings() {
        ShowSettingsUtil.getInstance().showSettingsDialog(project, ConverterConfigurable::class.java)
    }
}
