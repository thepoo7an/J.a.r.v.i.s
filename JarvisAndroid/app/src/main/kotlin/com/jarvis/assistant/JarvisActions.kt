package com.jarvis.assistant

/** Cross-entry-point extras shared by share sheet, tile and widget. */
object JarvisActions {
    /** Deep-link: open the assistant straight into listening mode (PTT). */
    const val EXTRA_AUTO_LISTEN = "com.jarvis.assistant.extra.AUTO_LISTEN"

    /** Deep-link: open the assistant and build+speak the morning brief right away. */
    const val EXTRA_AUTO_BRIEF = "com.jarvis.assistant.extra.AUTO_BRIEF"
}
