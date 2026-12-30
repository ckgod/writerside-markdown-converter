package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.MCBundle
import com.github.ckgod.markdownconverter.ai.AiException
import com.github.ckgod.markdownconverter.convert.ConversionProgress
import com.github.ckgod.markdownconverter.convert.Language
import com.github.ckgod.markdownconverter.settings.ConverterSettings
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.EditorTextField
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.intellij.util.ui.WrapLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.datatransfer.StringSelection
import javax.swing.JButton
import javax.swing.JPanel
import kotlin.time.Duration.Companion.milliseconds

class ConverterPanel(private val project: Project) : JPanel(BorderLayout()), Disposable {
    private val settings = ConverterSettings.getInstance()
    private val conversions = project.service<ConversionService>()

    private val input = editor(isViewer = false)
    private val output = editor(isViewer = true)
    private val languageBox = ComboBox(Language.entries.toTypedArray()).apply {
        renderer = textListCellRenderer { it?.displayName }
        item = settings.language
        addActionListener { settings.language = item }
    }
    private val semanticMarkupBox = JBCheckBox(MCBundle.message("semanticMarkup"), settings.semanticMarkup).apply {
        toolTipText = MCBundle.message("semanticMarkup.hint")
        addActionListener { settings.semanticMarkup = isSelected }
    }
    private val convertButton = JButton(MCBundle.message("convert")).apply { addActionListener { toggleConversion() } }
    private val copyButton = JButton(MCBundle.message("copy")).apply { addActionListener { copyResult() } }
    private val clearButton = JButton(MCBundle.message("clear")).apply { addActionListener { clear() } }
    private val providerLabel = JBLabel("", UIUtil.ComponentStyle.SMALL, UIUtil.FontColor.BRIGHTER)
    private val status = JBLabel().apply { setAllowAutoWrapping(true) }

    private var conversion: Job? = null

    init {
        val controls = JPanel(WrapLayout(FlowLayout.LEFT)).apply {
            listOf(languageBox, semanticMarkupBox, convertButton, copyButton, clearButton, providerLabel).forEach(::add)
        }
        val source = JPanel(BorderLayout()).apply {
            add(input, BorderLayout.CENTER)
            add(controls, BorderLayout.SOUTH)
        }
        val result = JPanel(BorderLayout()).apply {
            add(status, BorderLayout.NORTH)
            add(output, BorderLayout.CENTER)
        }
        status.border = JBUI.Borders.empty(4, 8)
        add(JBSplitter(true, 0.5f).apply { firstComponent = source; secondComponent = result }, BorderLayout.CENTER)
        input.setPlaceholder(MCBundle.message("input.hint"))
        showProvider()
    }

    fun showProvider() {
        val provider = settings.provider
        providerLabel.text = "${provider.displayName} · ${settings.model(provider)}"
    }

    override fun dispose() {
        conversion?.cancel()
    }

    private fun toggleConversion() {
        conversion?.let {
            it.cancel()
            return
        }
        if (input.text.isBlank()) {
            status.text = MCBundle.message("input.empty")
            return
        }
        conversion = conversions.launch {
            showRunning(true)
            try {
                convert()
            } catch (e: AiException) {
                status.text = e.message
            } catch (e: CancellationException) {
                status.text = MCBundle.message("status.cancelled")
                throw e
            } finally {
                conversion = null
                showRunning(false)
            }
        }
    }

    private suspend fun CoroutineScope.convert() {
        output.text = ""
        status.text = MCBundle.message("status.waiting")
        val progress = MutableStateFlow<ConversionProgress?>(null)
        val display = launch {
            progress.filterNotNull().collect {
                show(it)
                delay(REDRAW_INTERVAL)
            }
        }
        val result = try {
            conversions.convert(input.text) { progress.value = it }
        } finally {
            display.cancel()
        }
        showProvider()
        if (result == null) {
            status.text = MCBundle.message("status.notConfigured")
        } else {
            output.text = result.text
            status.text = describeProblems(result.problems)
        }
    }

    private fun show(progress: ConversionProgress) {
        when (progress) {
            is ConversionProgress.Writing -> {
                status.text = MCBundle.message("status.writing")
                output.text = progress.textSoFar
            }
            is ConversionProgress.Correcting -> status.text = MCBundle.message("status.correcting", progress.problemCount)
        }
    }

    private fun showRunning(running: Boolean) {
        convertButton.text = MCBundle.message(if (running) "cancel" else "convert")
        input.isEnabled = !running
        copyButton.isEnabled = !running
        clearButton.isEnabled = !running
    }

    private fun copyResult() {
        if (output.text.isNotEmpty()) CopyPasteManager.getInstance().setContents(StringSelection(output.text))
    }

    private fun clear() {
        input.text = ""
        output.text = ""
        status.text = ""
    }

    private fun editor(isViewer: Boolean): EditorTextField {
        val fileType = FileTypeManager.getInstance().getFileTypeByExtension("md")
        val document = EditorFactory.getInstance().createDocument("")
        return EditorTextField(document, project, fileType, isViewer, false).apply {
            setFontInheritedFromLAF(false)
            addSettingsProvider { editor ->
                editor.settings.isLineNumbersShown = true
                editor.settings.isUseSoftWraps = true
                editor.setVerticalScrollbarVisible(true)
            }
        }
    }

    private companion object {
        val REDRAW_INTERVAL = 150.milliseconds
    }
}
