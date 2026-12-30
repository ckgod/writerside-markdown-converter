package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.ai.AiProvider
import com.github.ckgod.markdownconverter.settings.ConverterSettings
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.UiInterceptors
import com.intellij.ui.UiInterceptors.UiInterceptor
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.JsonPrimitive
import java.net.InetSocketAddress

class ConvertInEditorActionTest : BasePlatformTestCase() {
    private lateinit var server: HttpServer
    private var answer = ""
    private var reviews = 0

    override fun setUp() {
        super.setUp()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/chat/completions") { exchange ->
            exchange.requestBody.readBytes()
            exchange.sendResponseHeaders(200, 0)
            val head = """{"id":"c","object":"chat.completion.chunk","created":1,"model":"m","choices":[{"index":0,"delta":"""
            val body = "data: $head{\"content\":${JsonPrimitive(answer)}},\"finish_reason\":null}]}\n\n" +
                "data: $head{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
        server.start()
        ConverterSettings.getInstance().apply {
            provider = AiProvider.COMPATIBLE
            serverUrl = "http://127.0.0.1:${server.address.port}/v1"
            setModel(AiProvider.COMPATIBLE, "m")
        }
    }

    override fun tearDown() {
        try {
            server.stop(0)
            ConverterSettings.getInstance().loadState(ConverterSettings.Values())
        } finally {
            super.tearDown()
        }
    }

    private fun closeReview(exitCode: Int, beforeClosing: () -> Unit = {}) =
        UiInterceptors.register(object : UiInterceptor<ReviewDialog>(ReviewDialog::class.java) {
            override fun doIntercept(component: ReviewDialog) {
                beforeClosing()
                component.close(exitCode)
                reviews++
            }
        })

    private fun convertAndWait() {
        myFixture.testAction(ConvertInEditorAction())
        PlatformTestUtil.waitWithEventsDispatching("No review", { reviews == 1 }, 20)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
    }

    fun `test replaces the selection after the review`() {
        answer = "## Setup {#setup}"
        myFixture.configureByText("a.md", "Before\n\n<selection>## Setup\n</selection>\nAfter")
        closeReview(DialogWrapper.OK_EXIT_CODE)
        convertAndWait()
        myFixture.checkResult("Before\n\n## Setup {#setup}\n\nAfter")
    }

    fun `test converts the whole file without a selection`() {
        answer = "# Title\n\n## Setup {#setup}"
        myFixture.configureByText("a.md", "# Title\n\n## Setup\n")
        closeReview(DialogWrapper.OK_EXIT_CODE)
        convertAndWait()
        myFixture.checkResult("# Title\n\n## Setup {#setup}\n")
    }

    fun `test changes nothing if the user cancels the review`() {
        answer = "changed"
        myFixture.configureByText("a.md", "text")
        closeReview(DialogWrapper.CANCEL_EXIT_CODE)
        convertAndWait()
        myFixture.checkResult("text")
    }

    fun `test keeps edits made in the meantime`() {
        answer = "changed"
        myFixture.configureByText("a.md", "te<caret>xt")
        closeReview(DialogWrapper.OK_EXIT_CODE) { myFixture.type("!") }
        convertAndWait()
        myFixture.checkResult("te!xt")
    }

    fun `test is offered for Markdown files only`() {
        myFixture.configureByText("a.md", "text")
        assertTrue(myFixture.testAction(ConvertInEditorActionProbe()).isEnabledAndVisible)
        myFixture.configureByText("a.txt", "text")
        assertFalse(myFixture.testAction(ConvertInEditorActionProbe()).isEnabledAndVisible)
    }

    /** Runs only the visibility check. */
    private class ConvertInEditorActionProbe : com.intellij.openapi.project.DumbAwareAction() {
        private val action = ConvertInEditorAction()
        override fun getActionUpdateThread() = action.actionUpdateThread
        override fun update(event: com.intellij.openapi.actionSystem.AnActionEvent) = action.update(event)
        override fun actionPerformed(event: com.intellij.openapi.actionSystem.AnActionEvent) = Unit
    }
}
