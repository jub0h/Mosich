package com.mosich.player.feature.onboarding.state

/**
 * Content phase of the onboarding flow.
 *
 * The phase decides WHICH content the persistent bottom panel shows. It is
 * deliberately independent from the panel anchor: changing the phase must never
 * rebuild the panel or the animated background, and collapsing the panel must
 * never change the phase.
 *
 * [storageKey] is the stable value written to the saved instance state.
 * Renaming a constant must never change its key, or a restored process would
 * lose the user's place in the flow.
 */
enum class OnboardingPhase(val storageKey: String) {

    /** First-run introduction. Only shown while setup is not completed. */
    WELCOME("welcome"),

    /** Required permissions plus optional theme and language configuration. */
    PERMISSIONS("permissions"),

    /** Library synchronization progress. */
    SCANNING("scanning");

    companion object {
        /**
         * Resolves a persisted key.
         *
         * The legacy names of the previous private `Phase` enum
         * (WELCOME / SETUP / LOADING) are still accepted so a process restored
         * across an app update keeps its phase instead of restarting the flow.
         * Unknown or missing values fall back to [WELCOME]; the caller then
         * applies the real default derived from setup state and permissions.
         */
        fun fromStorageKey(key: String?): OnboardingPhase = when (key) {
            WELCOME.storageKey, "WELCOME" -> WELCOME
            PERMISSIONS.storageKey, "SETUP" -> PERMISSIONS
            SCANNING.storageKey, "LOADING" -> SCANNING
            else -> WELCOME
        }
    }
}