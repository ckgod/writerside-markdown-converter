package com.github.ckgod.markdownconverter.ui

import com.github.ckgod.markdownconverter.MCBundle
import com.intellij.openapi.util.text.HtmlBuilder
import com.intellij.openapi.util.text.HtmlChunk

private const val SHOWN_PROBLEMS = 5

/** Text for a label under the result: either that all is well, or what the user should look at. */
internal fun describeProblems(problems: List<String>): String {
    if (problems.isEmpty()) return MCBundle.message("check.passed")
    val list = HtmlChunk.ul().children(problems.take(SHOWN_PROBLEMS).map { HtmlChunk.li().addText(it) })
    val html = HtmlBuilder().append(MCBundle.message("check.problems", problems.size)).append(list)
    val hidden = problems.size - SHOWN_PROBLEMS
    if (hidden > 0) html.append(MCBundle.message("check.more", hidden))
    return html.wrapWith(HtmlChunk.html()).toString()
}
