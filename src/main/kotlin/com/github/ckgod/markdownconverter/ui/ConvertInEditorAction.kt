package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.MCBundle
import com.github.ckgod.markdownconverter.ai.AiException
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.RangeMarker
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.ReadonlyStatusHandler
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.ide.progress.withBackgroundProgress

/** Converts a Markdown file, or the selected part of it, in place after the user has reviewed the changes. */
class ConvertInEditorAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE)
        val isSingleFile = event.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY).orEmpty().size <= 1
        event.presentation.isEnabledAndVisible = event.project != null && isSingleFile && file.isMarkdown()
        val hasSelection = event.getData(CommonDataKeys.EDITOR)?.selectionModel?.hasSelection() == true
        event.presentation.text = MCBundle.message(if (hasSelection) "action.selection" else "action.file")
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val document = FileDocumentManager.getInstance().getDocument(file) ?: return
        val selection = event.getData(CommonDataKeys.EDITOR)
            ?.takeIf { it.document == document }?.selectionModel?.takeIf { it.hasSelection() }
        val range = selection?.let { TextRange(it.selectionStart, it.selectionEnd) } ?: TextRange(0, document.textLength)
        convert(project, file, document, range)
    }

    private fun convert(project: Project, file: VirtualFile, document: Document, range: TextRange) {
        val original = document.getText(range)
        if (original.isBlank()) return
        val conversions = project.service<ConversionService>()
        val target = document.createRangeMarker(range)
        conversions.launch {
            try {
                val title = MCBundle.message("progress.title", file.name)
                val result = withBackgroundProgress(project, title) { conversions.convert(original) } ?: return@launch
                val review = ReviewDialog(project, file, original, original.keepOuterWhitespace(result.text), result.problems)
                review.show()
                if (review.isOK) replace(project, file, target, original, review.convertedText)
            } catch (e: AiException) {
                notify(project, e.message.orEmpty(), NotificationType.ERROR)
            } finally {
                target.dispose()
            }
        }
    }

    private fun replace(project: Project, file: VirtualFile, target: RangeMarker, original: String, converted: String) {
        val document = target.document
        if (!target.isValid || document.getText(target.textRange) != original) {
            notify(project, MCBundle.message("review.outdated", file.name), NotificationType.WARNING)
            return
        }
        if (ReadonlyStatusHandler.getInstance(project).ensureFilesWritable(listOf(file)).hasReadonlyFiles()) return
        WriteCommandAction.runWriteCommandAction(project, MCBundle.message("action.file"), null, {
            document.replaceString(target.startOffset, target.endOffset, converted)
        })
    }

    private fun notify(project: Project, text: String, type: NotificationType) {
        NotificationGroupManager.getInstance().getNotificationGroup("Writerside Markdown Converter")
            .createNotification(text, type)
            .notify(project)
    }

    private fun VirtualFile?.isMarkdown(): Boolean =
        this != null && !isDirectory && extension?.lowercase() in MARKDOWN_EXTENSIONS

    /** A selection often includes line breaks around the text, which the model doesn't return. */
    private fun String.keepOuterWhitespace(converted: String): String =
        takeWhile { it.isWhitespace() } + converted.trim() + takeLastWhile { it.isWhitespace() }

    private companion object {
        val MARKDOWN_EXTENSIONS = setOf("md", "markdown")
    }
}
