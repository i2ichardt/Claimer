package com.example.freegamesclaimer.store

import android.content.Context
import android.webkit.WebView
import org.json.JSONArray

data class ClaimStep(val state: String, val detail: String) {
    val final get() = state in FINAL_STATES

    companion object {
        private val FINAL_STATES = setOf("OWNED", "LOGIN", "CAPTCHA", "PAID", "UNAVAILABLE")

        /** evaluateJavascript hands back a JSON string literal, or null when the page was not ready. */
        fun parse(raw: String?): ClaimStep {
            val text = runCatching { JSONArray("[$raw]").optString(0) }.getOrNull().orEmpty()
            if (text.isBlank() || text == "null") return ClaimStep("WAITING", "page is loading")
            return ClaimStep(text.substringBefore(':'), text.substringAfter(':', ""))
        }
    }
}

/** Runs one step of assets/claim.js in a store page. */
object ClaimScript {
    @Volatile private var source: String? = null

    fun step(view: WebView, store: String, gogAutoAccept: Boolean, onStep: (ClaimStep) -> Unit) {
        val js = source ?: load(view.context).also { source = it }
        val safeStore = store.filter { it.isLetter() }
        view.evaluateJavascript("$js\nclaimStep('$safeStore', {gogAutoAccept: $gogAutoAccept});") { onStep(ClaimStep.parse(it)) }
    }

    private fun load(context: Context): String =
        context.assets.open("claim.js").bufferedReader().use { it.readText() }
}
