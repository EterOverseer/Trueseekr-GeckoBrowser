package com.example.browser.engine

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession

/**
 * Handles GeckoView JS alerts, confirms, prompts, HTTP Basic/Digest authentication,
 * and file upload chooser requests cleanly through native Android UI and SAF.
 */
class GeckoPromptHandler(
    private val contextProvider: () -> Context?,
    private val permissionDelegate: BrowserEnginePermissionDelegate,
) : GeckoSession.PromptDelegate {

    override fun onAlertPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.AlertPrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val ctx = contextProvider() ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        try {
            AlertDialog.Builder(ctx)
                .setTitle(prompt.title ?: "Alert")
                .setMessage(prompt.message.orEmpty())
                .setPositiveButton(android.R.string.ok) { _, _ -> result.complete(prompt.dismiss()) }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
        } catch (_: Throwable) {
            result.complete(prompt.dismiss())
        }
        return result
    }

    override fun onButtonPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ButtonPrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val ctx = contextProvider() ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        try {
            AlertDialog.Builder(ctx)
                .setTitle(prompt.title ?: "Confirm")
                .setMessage(prompt.message.orEmpty())
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE))
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
        } catch (_: Throwable) {
            result.complete(prompt.dismiss())
        }
        return result
    }

    override fun onTextPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.TextPrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val ctx = contextProvider() ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val input = EditText(ctx).apply {
            setText(prompt.defaultValue.orEmpty())
        }
        try {
            AlertDialog.Builder(ctx)
                .setTitle(prompt.title ?: "Prompt")
                .setMessage(prompt.message.orEmpty())
                .setView(input)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    result.complete(prompt.confirm(input.text?.toString().orEmpty()))
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    result.complete(prompt.dismiss())
                }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
        } catch (_: Throwable) {
            result.complete(prompt.dismiss())
        }
        return result
    }

    override fun onAuthPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.AuthPrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val ctx = contextProvider() ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * ctx.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        val userField = EditText(ctx).apply {
            hint = "Username"
            setText(prompt.authOptions.username.orEmpty())
        }
        val passField = EditText(ctx).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prompt.authOptions.password.orEmpty())
        }
        if ((prompt.authOptions.flags and GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) == 0) {
            container.addView(userField)
        }
        container.addView(passField)
        try {
            AlertDialog.Builder(ctx)
                .setTitle(prompt.title ?: "Authentication Required")
                .setMessage(prompt.message.orEmpty())
                .setView(container)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    val user = userField.text?.toString().orEmpty()
                    val pass = passField.text?.toString().orEmpty()
                    val response = if ((prompt.authOptions.flags and GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0) {
                        prompt.confirm(pass)
                    } else {
                        prompt.confirm(user, pass)
                    }
                    result.complete(response)
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    result.complete(prompt.dismiss())
                }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
        } catch (_: Throwable) {
            result.complete(prompt.dismiss())
        }
        return result
    }

    override fun onFilePrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.FilePrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        val allowMultiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
        val mimes = prompt.mimeTypes?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")
        permissionDelegate.onRequestFileChooser(
            EngineFileChooserRequest(
                mimeTypes = mimes,
                allowMultiple = allowMultiple,
                onResult = { uris ->
                    val ctx = contextProvider()
                    if (uris.isNullOrEmpty() || ctx == null) {
                        result.complete(prompt.dismiss())
                    } else {
                        runCatching {
                            if (allowMultiple) {
                                result.complete(prompt.confirm(ctx, uris))
                            } else {
                                result.complete(prompt.confirm(ctx, uris.first()))
                            }
                        }.onFailure {
                            result.complete(prompt.dismiss())
                        }
                    }
                },
            ),
        )
        return result
    }

    override fun onChoicePrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ChoicePrompt,
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val ctx = contextProvider() ?: return GeckoResult.fromValue(prompt.dismiss())
        val items = prompt.choices.map { it.label }.toTypedArray()
        if (items.isEmpty()) return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        try {
            AlertDialog.Builder(ctx)
                .setTitle(prompt.title ?: "Select")
                .setItems(items) { _, index ->
                    val chosen = prompt.choices.getOrNull(index)
                    if (chosen != null) {
                        result.complete(prompt.confirm(chosen))
                    } else {
                        result.complete(prompt.dismiss())
                    }
                }
                .setOnCancelListener { result.complete(prompt.dismiss()) }
                .show()
        } catch (_: Throwable) {
            result.complete(prompt.dismiss())
        }
        return result
    }
}
