package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.MCBundle
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.JComponent
import javax.swing.JPanel

/** Shows the source next to the converted text, which can still be edited before it is applied. */
class ReviewDialog(
    private val project: Project,
    private val file: VirtualFile,
    private val original: String,
    converted: String,
    private val problems: List<String>,
) : DialogWrapper(project) {
    private val convertedDocument = EditorFactory.getInstance().createDocument(converted)

    val convertedText: String get() = convertedDocument.text

    init {
        title = MCBundle.message("review.title", file.name)
        setOKButtonText(MCBundle.message("review.apply"))
        init()
    }

    override fun createCenterPanel(): JComponent {
        val contents = DiffContentFactory.getInstance()
        val diff = DiffManager.getInstance().createRequestPanel(project, disposable, window)
        diff.setRequest(
            SimpleDiffRequest(
                null,
                contents.create(project, original, file.fileType),
                contents.create(project, convertedDocument, file.fileType),
                MCBundle.message("review.before"),
                MCBundle.message("review.after"),
            ),
        )
        return JPanel(BorderLayout(0, JBUI.scale(8))).apply {
            preferredSize = Dimension(JBUI.scale(1000), JBUI.scale(650))
            add(diff.component, BorderLayout.CENTER)
            add(JBLabel(describeProblems(problems)).apply { setAllowAutoWrapping(true) }, BorderLayout.SOUTH)
        }
    }

    override fun getDimensionServiceKey() = "WritersideMarkdownConverter.Review"
}
