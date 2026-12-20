// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.writing

/**
 * Pre-send policy for AI writing actions (Batch B finishing).
 *
 * Decides, before anything leaves the device, whether a writing action
 * sends straight to the provider, asks first, falls back to the on-device
 * rule-based fixer, or stops because no API key is configured. Pure Kotlin;
 * the Android layer supplies the facts (flavor, key presence, the user's
 * disclosure setting) and renders the result.
 *
 * Default: disclosure ON for cloud sends. Bringing your own key consents to
 * using that provider in general, not to each send's scope: with no
 * selection the writing layer reads the whole text field, so one tap can
 * send far more than the sentence the user was looking at. The preview
 * strip cannot fix that — it appears after the text has already been sent,
 * and a sent text cannot be unsent. So the confirm shows the provider, the
 * exact length and whether the scope is the selection or the whole field,
 * and that tap is the consent for this send. It is asked on every cloud
 * send while enabled (scope and length vary per send, so a first-send-only
 * prompt would go stale), never for on-device actions (nothing leaves the
 * device), and the user can turn it off in Settings once the behaviour is
 * understood.
 *
 * No key configured (cloud flavor): never fake an AI result. A fix request
 * goes straight to the labelled on-device rules; a style action (formal,
 * synonyms, ...) is offered the rules with an honest explanation that rules
 * only fix spelling/grammar; translate and custom AI keys stop with a
 * needs-key message, because rules cannot do what was asked.
 */
object WritingSendPolicy {

    /** What the user asked for, in terms of what the rules can substitute. */
    enum class Kind { FIX, STYLE, TRANSLATE, CUSTOM }

    enum class Decision {
        /** Dispatch to the provider now. */
        SEND,

        /** Show the pre-send disclosure; dispatch only on the user's tap. */
        CONFIRM,

        /** No key: run the on-device rule-based fix instead. */
        RULE_FIX,

        /** No key: offer the on-device rules, explaining their limits. */
        OFFER_RULE_FIX,

        /** No key and rules cannot substitute: stop, say a key is needed. */
        NEEDS_KEY
    }

    fun kindOf(action: WritingAction?): Kind = when (action) {
        WritingAction.FIX -> Kind.FIX
        WritingAction.TRANSLATE -> Kind.TRANSLATE
        null -> Kind.CUSTOM
        else -> Kind.STYLE
    }

    /**
     * [onDevice] = the offline flavor / on-device model path, where text
     * never leaves the device. [hasKey] = a key/token is configured for the
     * selected cloud provider. [disclosureEnabled] = the user's pre-send
     * disclosure setting (default on).
     */
    fun decide(
        kind: Kind,
        onDevice: Boolean,
        hasKey: Boolean,
        disclosureEnabled: Boolean
    ): Decision = when {
        onDevice -> Decision.SEND
        !hasKey -> when (kind) {
            Kind.FIX -> Decision.RULE_FIX
            Kind.STYLE -> Decision.OFFER_RULE_FIX
            Kind.TRANSLATE, Kind.CUSTOM -> Decision.NEEDS_KEY
        }
        disclosureEnabled -> Decision.CONFIRM
        else -> Decision.SEND
    }

    /** Character count as the user would count it (code points, not UTF-16 units). */
    fun charCount(text: String): Int = text.codePointCount(0, text.length)

    fun wordCount(text: String): Int =
        text.split(WHITESPACE).count { it.isNotEmpty() }

    /**
     * The pre-send disclosure body: provider, exact length, and scope.
     * English source text, like [WritingPrompts.disclosure] (TODO i18n).
     */
    fun preSendMessage(providerLabel: String, text: String, hasSelection: Boolean): String {
        val scope = if (hasSelection) {
            "This is your selected text."
        } else {
            "Nothing is selected, so this is the whole text field."
        }
        return "Send ${charCount(text)} characters (${wordCount(text)} words) " +
            "to $providerLabel?\n$scope\n" +
            "Avoid using AI writing for passwords or one-time codes."
    }

    /**
     * Body of the no-key offer for a style action: rules are offered for
     * what they are, never dressed up as the AI action that was tapped.
     */
    fun noKeyOfferMessage(providerLabel: String, actionLabel: String): String =
        "No API key is set for $providerLabel, so \"$actionLabel\" cannot run. " +
            "On-device rules can still fix spelling, grammar and punctuation " +
            "without sending your text anywhere — they cannot rewrite style " +
            "or give synonyms."

    private val WHITESPACE = Regex("\\s+")
}
