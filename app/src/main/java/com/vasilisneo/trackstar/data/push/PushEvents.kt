package com.vasilisneo.trackstar.data.push

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

// Pushes that should refresh what's on screen while the app is open (the notification still shows).
// iOS: Notification.Name.bookingsChanged, posted from AppDelegate's willPresent.
object PushEvents {
    private val _bookingsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Someone booked / cancelled, or a session changed: the booking cards reload. */
    val bookingsChanged: SharedFlow<Unit> = _bookingsChanged

    fun bookingPushArrived() { _bookingsChanged.tryEmit(Unit) }
}
