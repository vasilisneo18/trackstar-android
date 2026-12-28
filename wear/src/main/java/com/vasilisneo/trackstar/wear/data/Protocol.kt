package com.vasilisneo.trackstar.wear.data

// The Data Layer paths shared with the phone (app/…/data/wear/WearProtocol.kt — keep them the same).
// Payloads are JSON with the same keys the iPhone ↔ Apple Watch link uses.
//  - Each side's latest state is a data item (it waits for the other side, the newest replaces it):
//    the phone's day (plan, cards, its workout and recording), the watch's workout and recording.
//  - Changes that matter now also go as a message when the other side is connected.
//  - A finished workout or activity is a data item of its own, kept until the phone has saved it
//    (it deletes it), so nothing is lost while the phone is away.
//  - Pause / resume / save / discard of the other device's recording is a request with a reply.
object Protocol {
    const val PHONE_CONTEXT = "/trackstar/phone/context"
    const val WATCH_CONTEXT = "/trackstar/watch/context"
    const val MESSAGE = "/trackstar/msg"
    const val FINISHED_PREFIX = "/trackstar/watch/finished/"
    const val COMMAND = "/trackstar/command"
    const val KEY_JSON = "json"
    /** Declared in res/values/wear.xml on each side. */
    const val PHONE_CAPABILITY = "trackstar_phone_app"
    const val WATCH_CAPABILITY = "trackstar_watch_app"
}
