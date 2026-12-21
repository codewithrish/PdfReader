package com.codewithrish.pdfreader.core.analytics

internal enum class GrowthEvent(val key: String) {
    DOCUMENT_OPEN("document_open"),
    GALLERY_FILTER("gallery_filter"),
    MEDIA_IMPORT("media_import"),
    PDF_TOOL_OPEN("pdf_tool_open"),
    PDF_TOOL_COMPLETE("pdf_tool_complete"),
    PDF_TOOL_EXPORT("pdf_tool_export"),
    TOOL_PIN_CHANGE("tool_pin_change"),
    NOTE_CREATE("note_create"),
    NOTE_VOICE_SAVE("note_voice_save"),
    NOTE_VOICE_PLAY("note_voice_play"),
    NOTE_BACKUP("note_backup"),
    NOTE_RESTORE("note_restore"),
    NOTE_REMINDER_SET("note_reminder_set"),
    NOTE_PDF_EXPORT("note_pdf_export"),
    REMINDER_CREATE("reminder_create"),
    REMINDER_COMPLETE("reminder_complete"),
    REMINDER_SNOOZE("reminder_snooze"),
    SEARCH_OPEN("search_open"),
    VIDEO_READY("video_ready"),
    VIDEO_COMPLETE("video_complete"),
    VIDEO_FULLSCREEN("video_fullscreen"),
    VIDEO_CONTROL_LOCK("video_control_lock"),
    VIDEO_TRACK_CHANGE("video_track_change"),
    VIDEO_SPEED_CHANGE("video_speed_change"),
    KAJU_OPEN("kaju_open"),
    KAJU_VOICE_START("kaju_voice_start"),
    KAJU_COMMAND("kaju_command"),
}

internal fun AnalyticsHelper.track(event: GrowthEvent, vararg params: Pair<String, String>) {
    logEvent(AnalyticsEvent(event.key, params.map { (key, value) -> AnalyticsEvent.Param(key, value) }))
}
