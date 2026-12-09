package com.vasilisneo.trackstar.ui.screens.main.coach

// The coach's booking cover photo: the backdrop of the Session booking card (the coach tab's tile
// and the Book session card on clients' Home), and the framer the coach drags it into place with.
// iOS: BookingCover.swift.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.components.GlassCircleIconButton
import com.vasilisneo.trackstar.ui.i18n.Text
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import com.vasilisneo.trackstar.ui.theme.trackstarBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.material3.Text as RawText

private val CoverShade = Brush.linearGradient(
    0f to Color.Black.copy(alpha = 0.55f), 0.5f to Color.Black.copy(alpha = 0.1f), 1f to Color.Black.copy(alpha = 0.6f),
    start = Offset.Zero, end = Offset(0f, Float.POSITIVE_INFINITY),
)

/** The inside of a booking card: the cover photo darkened for legible text, or a graphite
 *  gradient with a large faded calendar when there's no cover. */
@Composable
fun BookingCoverBackdrop(url: String?, modifier: Modifier = Modifier, local: Uri? = null, iconSize: Dp = 64.dp) {
    val model: Any? = local ?: url?.takeIf { it.isNotBlank() }
    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1A1A1A), Color(0xFF3D3D3D))))) {
        if (model == null) {
            Icon(Icons.Filled.EventAvailable, null, tint = Color.White.copy(alpha = 0.12f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 12.dp).size(iconSize))
        } else {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(CoverShade))
        }
    }
}

/** The card the cover is framed in: the same size and shape as the booking card on Home, with its
 *  title on top, so the coach sees how it will look. Drag to move, pinch to zoom. [onDone] gets
 *  the cropped photo as a local file. */
@Composable
internal fun BookingCoverFramer(source: Uri, title: String, onDismiss: () -> Unit, onDone: (Uri) -> Unit) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        bitmap = withContext(Dispatchers.IO) {
            CommunityStore.jpeg(context, source, 2400)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
        failed = bitmap == null
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(IntSize.Zero) }

    fun displaySize(b: Bitmap): Pair<Float, Float> {
        val fill = max(frame.width / b.width.toFloat(), frame.height / b.height.toFloat()) * zoom
        return b.width * fill to b.height * fill
    }
    fun clamped(o: Offset, b: Bitmap): Offset {
        val (w, h) = displaySize(b)
        val mx = max(0f, (w - frame.width) / 2)
        val my = max(0f, (h - frame.height) / 2)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().trackstarBackground().statusBarsPadding().navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(44.dp)) {
                GlassCircleIconButton(onClick = onDismiss, icon = Icons.Filled.Close, contentDescription = "Cancel")
                Spacer(Modifier.weight(1f))
                val b = bitmap
                Box(Modifier.clip(CircleShape).background(TrackstarAccent.copy(alpha = if (b != null) 1f else 0.4f))
                    .clickable(enabled = b != null) {
                        if (b != null) crop(context, b, frame, zoom, offset)?.let(onDone)
                        onDismiss()
                    }
                    .padding(horizontal = 16.dp).height(38.dp), contentAlignment = Alignment.Center) {
                    Text("Use photo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Cover photo", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Drag and pinch to fit it in the card. This is how your athletes see it on their Home.",
                    fontSize = 15.sp, color = Color.White.copy(alpha = 0.55f))
            }

            // The card, as on Home.
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(164.dp).clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.5.dp, TrackstarAccent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                .padding(10.dp)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A1A1A))
                    .onSizeChanged { frame = it; bitmap?.let { b -> offset = clamped(offset, b) } }
                    .pointerInput(bitmap) {
                        val b = bitmap ?: return@pointerInput
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                            offset = clamped(offset + pan, b)
                        }
                    }) {
                    val b = bitmap
                    if (b != null && frame.width > 0) {
                        val image = remember(b) { b.asImageBitmap() }
                        Canvas(Modifier.fillMaxSize()) {
                            val (w, h) = displaySize(b)
                            drawImage(image,
                                dstOffset = IntOffset(((size.width - w) / 2 + offset.x).roundToInt(), ((size.height - h) / 2 + offset.y).roundToInt()),
                                dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                        }
                        Box(Modifier.fillMaxSize().background(CoverShade))
                    } else if (!failed) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp).align(Alignment.Center))
                    } else {
                        Text("Couldn't read that photo", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.Center))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CalendarMonth, null, tint = TrackstarAccent, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    RawText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Icon(Icons.Filled.PanTool, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Drag to move · Pinch to zoom", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f))
            }
        }
    }
}

/** The part of the photo inside the frame, at the card's shape, saved as a JPEG in the cache. */
private fun crop(context: Context, b: Bitmap, frame: IntSize, zoom: Float, offset: Offset): Uri? {
    if (frame.width <= 0 || frame.height <= 0) return null
    val fill = max(frame.width / b.width.toFloat(), frame.height / b.height.toFloat()) * zoom
    val w = b.width * fill
    val h = b.height * fill
    val outW = 1200
    val k = outW / frame.width.toFloat()
    val outH = (frame.height * k).roundToInt()
    val left = ((frame.width - w) / 2 + offset.x) * k
    val top = ((frame.height - h) / 2 + offset.y) * k
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(b, null, RectF(left, top, left + w * k, top + h * k),
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    // A new name each time, so the preview doesn't show a cached earlier crop.
    val dir = File(context.cacheDir, "booking_cover").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
    val file = File(dir, "cover_${System.currentTimeMillis()}.jpg")
    file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    return Uri.fromFile(file)
}
