package com.github.ckgod.markdownconverter.settings

import com.github.ckgod.markdownconverter.MCBundle
import com.github.ckgod.markdownconverter.ai.AiConnection
import com.github.ckgod.markdownconverter.ai.AiException
import com.github.ckgod.markdownconverter.ai.AiProvider
import com.github.ckgod.markdownconverter.ai.KoogAiClient
import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.asContextElement
import com.intellij.openapi.components.service
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.CollectionComboBoxModel
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.swing.JButton
import javax.swing.JComponent

class ConverterConfigurable : Configurable {
    /** What the user entered for one provider. Switching the provider keeps the entries of the others. */
    private data class Draft(val apiKey: String, val model: String)

    private val settings = ConverterSettings.getInstance()
    private val keyStore = service<ApiKeyStore>()

    private val saved = mutableMapOf<AiProvider, Draft>()
    private val drafts = mutableMapOf<AiProvider, Draft>()
    private var shownProvider = settings.provider

    private val providerBox = ComboBox(AiProvider.entries.toTypedArray()).apply {
        renderer = textListCellRenderer { it?.displayName }
    }
    private val keyField = JBPasswordField().apply { columns = 30 }
    private val keyLink = ActionLink(MCBundle.message("settings.key.create")) {
        shownProvider.keyPageUrl?.let(BrowserUtil::browse)
    }
    private val serverField = JBTextField(30).apply { emptyText.text = "http://localhost:11434/v1" }
    private val modelBox = ComboBox(CollectionComboBoxModel<String>()).apply {
        isEditable = true
        setMinimumAndPreferredWidth(JBUI.scale(300))
    }
    private val testButton = JButton(MCBundle.message("settings.test")).apply { addActionListener { testConnection() } }
    private val status = JBLabel().apply { setAllowAutoWrapping(true) }
    private lateinit var serverRow: Row

    private var scope: CoroutineScope? = null
    private var test: Job? = null

    override fun getDisplayName(): String = MCBundle.message("pluginName")

    override fun createComponent(): JComponent {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.EDT + ModalityState.any().asContextElement())
        val content = panel {
            row(MCBundle.message("settings.provider")) { cell(providerBox) }
            serverRow = row(MCBundle.message("settings.server")) {
                cell(serverField).comment(MCBundle.message("settings.server.hint"))
            }
            row(MCBundle.message("settings.key")) {
                cell(keyField).comment(MCBundle.message("settings.key.hint"))
                cell(keyLink)
            }
            row(MCBundle.message("settings.model")) {
                cell(modelBox)
                cell(testButton)
            }
            row("") { cell(status).align(AlignX.FILL) }
        }
        providerBox.addActionListener { switchProvider(providerBox.item) }
        return content
    }

    override fun reset() {
        test?.cancel()
        showStatus("")
        saved.clear()
        drafts.clear()
        serverField.text = settings.serverUrl
        providerBox.item = settings.provider
        show(settings.provider)
    }

    override fun isModified(): Boolean {
        rememberDraft()
        return providerBox.item != settings.provider || serverUrl() != settings.serverUrl || changedDrafts().isNotEmpty()
    }

    override fun apply() {
        rememberDraft()
        settings.provider = providerBox.item
        settings.serverUrl = serverUrl()
        for ((provider, draft) in changedDrafts()) {
            if (draft.apiKey != saved.getValue(provider).apiKey) keyStore.set(provider, draft.apiKey)
            settings.setModel(provider, draft.model)
            saved[provider] = draft
        }
    }

    override fun disposeUIResources() {
        scope?.cancel()
        scope = null
    }

    private fun changedDrafts(): Map<AiProvider, Draft> = drafts.filter { (provider, draft) -> draft != saved[provider] }

    private fun switchProvider(provider: AiProvider) {
        if (provider == shownProvider) return
        rememberDraft()
        test?.cancel()
        showStatus("")
        show(provider)
    }

    private fun show(provider: AiProvider) {
        shownProvider = provider
        serverRow.visible(provider == AiProvider.COMPATIBLE)
        keyLink.isVisible = provider.keyPageUrl != null
        modelBox.model = CollectionComboBoxModel()
        val draft = drafts[provider]
        if (draft != null) {
            fill(draft)
            return
        }
        fill(Draft("", settings.model(provider)))
        setEditable(false)
        scope?.launch {
            val loaded = Draft(keyStore.get(provider), settings.model(provider))
            saved[provider] = loaded
            drafts[provider] = loaded
            if (shownProvider == provider) {
                fill(loaded)
                setEditable(true)
            }
        }
    }

    private fun fill(draft: Draft) {
        keyField.text = draft.apiKey
        modelBox.item = draft.model
        setEditable(true)
    }

    private fun setEditable(editable: Boolean) {
        keyField.isEnabled = editable
        modelBox.isEnabled = editable
        testButton.isEnabled = editable
    }

    /** Does nothing while the saved key is still loading, because the empty field would overwrite it. */
    private fun rememberDraft() {
        if (shownProvider in saved) drafts[shownProvider] = enteredDraft()
    }

    private fun enteredDraft() = Draft(
        apiKey = String(keyField.password).trim(),
        model = (modelBox.editor.item as? String).orEmpty().trim(),
    )

    private fun serverUrl(): String = serverField.text.trim()

    private fun testConnection() {
        val draft = enteredDraft()
        val connection = AiConnection(shownProvider, draft.model, draft.apiKey, serverUrl())
        test?.cancel()
        test = scope?.launch {
            showStatus(MCBundle.message("settings.test.running"))
            testButton.isEnabled = false
            try {
                if (connection.provider != AiProvider.COMPATIBLE && connection.apiKey.isEmpty()) {
                    throw AiException(MCBundle.message("settings.test.noKey"))
                }
                val models = KoogAiClient(connection).models()
                val current = enteredDraft().model
                modelBox.model = CollectionComboBoxModel(models)
                modelBox.item = current.ifEmpty { models.firstOrNull().orEmpty() }
                if (current.isEmpty() || current in models) {
                    showStatus(MCBundle.message("settings.test.success", models.size), succeeded = true)
                } else {
                    showStatus(MCBundle.message("settings.test.modelMissing", current), succeeded = false)
                }
            } catch (e: AiException) {
                showStatus(e.message.orEmpty(), succeeded = false)
            } finally {
                testButton.isEnabled = true
            }
        }
    }

    private fun showStatus(text: String, succeeded: Boolean? = null) {
        status.text = text
        status.icon = when (succeeded) {
            null -> null
            true -> AllIcons.General.InspectionsOK
            false -> AllIcons.General.Error
        }
    }
}
