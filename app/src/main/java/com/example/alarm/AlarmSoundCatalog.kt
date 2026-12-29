package com.example.alarm

/**
 * Deterministic catalog of built-in native alarm sounds plus a user-selected
 * custom audio file option. Never chooses or falls back to a random sound.
 */
enum class AlarmSoundOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isCustom: Boolean = false,
) {
    CLASSIC_ALARM(
        id = "classic_alarm",
        displayName = "Classic Alarm",
        subtitle = "Rhythmic digital alarm clock double-beep pulse",
    ),
    EMERGENCY_SIREN(
        id = "emergency_siren",
        displayName = "Emergency Siren",
        subtitle = "Sweeping rising-and-falling emergency wail",
    ),
    POLICE_ALERT(
        id = "police_alert",
        displayName = "Police Alert",
        subtitle = "Urgent alternating two-tone hi-lo siren",
    ),
    LOUD_WARNING(
        id = "loud_warning",
        displayName = "Loud Warning",
        subtitle = "High-output dual-frequency warning horn",
    ),
    CONTINUOUS_ALARM(
        id = "continuous_alarm",
        displayName = "Continuous Alarm",
        subtitle = "Steady penetrating beacon tone with pulse",
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom Sound",
        subtitle = "Select an audio file from your Android phone",
        isCustom = true,
    );

    companion object {
        val BUILT_IN: List<AlarmSoundOption> = entries.filter { !it.isCustom }

        fun fromId(id: String?): AlarmSoundOption =
            entries.firstOrNull { it.id == id } ?: CLASSIC_ALARM
    }
}

data class AlarmSoundPreference(
    val soundId: String = AlarmSoundOption.CLASSIC_ALARM.id,
    val customUri: String = "",
    val customDisplayName: String = "",
) {
    val option: AlarmSoundOption
        get() = AlarmSoundOption.fromId(soundId)

    val effectiveLabel: String
        get() = if (option == AlarmSoundOption.CUSTOM) {
            customDisplayName.ifBlank { "Custom Audio File" }
        } else {
            option.displayName
        }

    val isCustomConfigured: Boolean
        get() = option != AlarmSoundOption.CUSTOM || customUri.isNotBlank()
}
