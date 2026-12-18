package com.vasilisneo.trackstar.ui.screens.main.activity

// Share image: pick the look (Map or Photo, with a photo taken or chosen from the library), preview
// it and share it. On the photo the route sits in an editing box — drag to move it, a corner dot or
// a pinch to resize it, Route to hide it; the box is only on the preview. iOS: ShareImageSheet in
// ActivityShare.swift.

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.vasilisneo.trackstar.data.activity.coordinates
import com.vasilisneo.trackstar.data.activity.displayTitle
import com.vasilisneo.trackstar.data.api.RecordedActivity
import com.vasilisneo.trackstar.data.community.CommunityStore
import com.vasilisneo.trackstar.ui.components.loadingShimmer
import com.vasilisneo.trackstar.ui.i18n.tr
import com.vasilisneo.trackstar.ui.theme.TrackstarAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private const val CARD_W = ActivityShare.CARD_W
private const val CARD_H = ActivityShare.CARD_H

/** [mapCard] is the Map look, already drawn (with the detail screen's map). [initialPhoto]: debug demo only. */
@Composable
fun ShareImageScreen(activity: RecordedActivity, mapCard: Bitmap?, icon: VectorPainter, steps: Int?,
                     initialPhoto: Bitmap? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val route = remember(activity.clientId) { activity.coordinates }
    val hasRoute = route.size > 1
    val (aspectW, aspectH) = remember(route) { ActivityShare.routeAspect(route) }

    var photoLook by remember { mutableStateOf(initialPhoto != null) }
    var photo by remember { mutableStateOf(initialPhoto) }
    /** The photo card without the route (the preview draws the route live on top). */
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var showRoute by remember { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }

    // Route place and size in card units; starts tucked into the top-right corner by its own shape.
    val startSize = ActivityShare.DEFAULT_ROUTE_SIZE
    var routeSize by remember { mutableFloatStateOf(startSize) }
    var routeX by remember { mutableFloatStateOf(CARD_W - 20 - startSize * aspectW / 2) }
    var routeY by remember { mutableFloatStateOf(20 + startSize * aspectH / 2) }
    val maxSize = minOf(CARD_W / aspectW, CARD_H / aspectH)
    fun clamp() {
        val hw = routeSize * aspectW / 2; val hh = routeSize * aspectH / 2
        routeX = routeX.coerceIn(hw, CARD_W - hw); routeY = routeY.coerceIn(hh, CARD_H - hh)
    }

    fun use(bitmap: Bitmap) {
        photo = bitmap
        photoLook = true
    }
    LaunchedEffect(photo) {
        val p = photo ?: return@LaunchedEffect
        base = ActivityShare.photoImage(activity, p, icon, steps, route = null, scale = 2f)
        loading = false
    }
    fun load(uri: Uri) {
        loading = true
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                CommunityStore.jpeg(context, uri, 1600)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
            if (bmp != null) use(bmp) else loading = false
        }
    }
    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::load) }
    val cameraFile = remember { File(File(context.cacheDir, "shared").apply { mkdirs() }, "camera.jpg") }
    val cameraUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cameraFile) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(cameraUri) }
    // The app declares CAMERA (QR scanning), so the camera app may only be opened once it's granted.
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) camera.launch(cameraUri)
    }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    fun takePhoto() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera.launch(cameraUri)
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    fun chooseFromLibrary() = library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val canShare = !photoLook || (photo != null && !loading)
    fun share() {
        if (!canShare || sharing) return
        sharing = true
        scope.launch {
            runCatching {
                val image = if (photoLook) ActivityShare.photoImage(activity, photo!!, icon, steps,
                    route = if (showRoute && hasRoute) RoutePlacement(routeX, routeY, routeSize) else null)
                else mapCard
                if (image != null) ActivityShare.debugImageSink?.invoke(image) ?: ActivityShare.present(context, image, activity.displayTitle)
            }
            sharing = false
        }
    }

    // A page sheet that only moves by its grabber, so dragging the route never drags the sheet; a
    // stray tap above it doesn't close it either (the photo and route would be lost) — X, swipe
    // down on the grabber or back.
    LockedSheet(onDismissRequest = onClose, closeOnTapAbove = false) { close ->
        Column(Modifier.fillMaxSize().padding(top = 18.dp, bottom = LocalBarInsets.current.bottom)) {
            Box(Modifier.padding(start = 16.dp, top = 8.dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))
                .clickable(onClick = close).testTag("shareImage.close"), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, tr("Close"), tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Text(tr("Share image"), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 14.dp))
            Column(Modifier.weight(1f).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LookTabs(photoLook) { photoLook = it }

                // The card at the screen's width.
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(CARD_W / CARD_H).clip(RoundedCornerShape(20.dp))) {
                    val density = LocalDensity.current
                    val unitPx = with(density) { maxWidth.toPx() } / CARD_W   // px per card unit
                    val unitDp = maxWidth.value / CARD_W
                    when {
                        !photoLook -> mapCard?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                            ?: Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)))
                        loading -> Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)).loadingShimmer(true, 0.dp))
                        photo == null -> EmptyPhoto(hasCamera, ::takePhoto, ::chooseFromLibrary)
                        else -> {
                            base?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                            if (showRoute && hasRoute) {
                                val w = routeSize * aspectW; val h = routeSize * aspectH
                                Canvas(Modifier.fillMaxSize()) {
                                    val rect = RectF((routeX - w / 2) * unitPx, (routeY - h / 2) * unitPx, (routeX + w / 2) * unitPx, (routeY + h / 2) * unitPx)
                                    val path = ActivityShare.routePath(route, rect).asComposePath()
                                    drawPath(path, Color.Black.copy(alpha = 0.35f), style = Stroke(5.5f * unitPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    drawPath(path, Color.White, style = Stroke(3.5f * unitPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                                // The editing box: drag inside to move, pinch or a corner dot to resize.
                                val pad = 8f
                                val boxW = w * unitDp + pad * 2; val boxH = h * unitDp + pad * 2
                                Box(Modifier
                                    .offset { IntOffset(((routeX - w / 2) * unitPx - pad * density.density).roundToInt(), ((routeY - h / 2) * unitPx - pad * density.density).roundToInt()) }
                                    .size(boxW.dp, boxH.dp)
                                    .pointerInput(unitPx) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            routeSize = (routeSize * zoom).coerceIn(40f, maxSize)
                                            routeX += pan.x / unitPx; routeY += pan.y / unitPx
                                            clamp()
                                        }
                                    }
                                    .testTag("shareImage.routeHandle")) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        drawRect(Color.White.copy(alpha = 0.9f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                                    }
                                    listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f).forEachIndexed { i, (sx, sy) ->
                                        Box(Modifier
                                            .align(Alignment.Center)
                                            .offset((sx * boxW / 2).dp, (sy * boxH / 2).dp)
                                            .size(36.dp)
                                            .pointerInput(unitPx) {
                                                detectDragGestures { change, drag ->
                                                    change.consume()
                                                    // Outwards along the corner's diagonal grows it, inwards shrinks it.
                                                    val out = (drag.x * sx + drag.y * sy) / unitPx / 2
                                                    val half = routeSize * maxOf(aspectW, aspectH) / 2
                                                    routeSize = (routeSize * (half + out) / half).coerceIn(40f, maxSize)
                                                    clamp()
                                                }
                                            }
                                            .testTag("shareImage.routeCorner$i"),
                                            contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White).border(1.dp, Color.Black.copy(alpha = 0.25f), CircleShape))
                                        }
                                    }
                                }
                            }
                            // Change the picture / hide the route, top-left (not part of the shared image).
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box {
                                    GlassChip(Icons.Filled.PhotoLibrary, tr("Change photo"), "shareImage.changePhoto") {
                                        if (hasCamera) menuOpen = true else chooseFromLibrary()
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(text = { Text(tr("Take photo")) }, leadingIcon = { Icon(Icons.Filled.PhotoCamera, null) },
                                            onClick = { menuOpen = false; takePhoto() })
                                        DropdownMenuItem(text = { Text(tr("Choose from library")) }, leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) },
                                            onClick = { menuOpen = false; chooseFromLibrary() })
                                    }
                                }
                                if (hasRoute) GlassChip(if (showRoute) Icons.Filled.CheckCircle else Icons.Outlined.Circle, tr("Route"), "shareImage.route") {
                                    showRoute = !showRoute
                                }
                            }
                        }
                    }
                }
                if (photoLook && photo != null && !loading && showRoute && hasRoute) {
                    Text(tr("Drag the route to move it, drag a corner to resize it."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                }
            }
            // Share, white.
            Row(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp).fillMaxWidth().height(54.dp)
                .clip(CircleShape).background(Color.White.copy(alpha = if (canShare) 1f else 0.35f))
                .clickable(enabled = canShare) { share() }.testTag("shareImage.share"),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (sharing) com.vasilisneo.trackstar.ui.components.LoadingCircle(Color.Black, size = 18.dp)
                else {
                    Icon(Icons.Filled.IosShare, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Share"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                }
            }
        }
    }
}

/** Map / Photo: a slim glass pill whose selected bubble slides between the two. */
@Composable
private fun LookTabs(photo: Boolean, onPick: (Boolean) -> Unit) {
    val thumbX by animateDpAsState(if (photo) 107.dp else 0.dp, spring(dampingRatio = 0.75f), label = "lookThumb")
    Box(Modifier.width(220.dp).height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))
        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape).padding(3.dp)) {
        Box(Modifier.offset(x = thumbX).width(107.dp).height(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape))
        Row(Modifier.fillMaxSize()) {
            LookTab(Icons.Filled.Map, tr("Map"), !photo, "shareImage.map", Modifier.weight(1f)) { onPick(false) }
            LookTab(Icons.Filled.Photo, tr("Photo"), photo, "shareImage.photo", Modifier.weight(1f)) { onPick(true) }
        }
    }
}

@Composable
private fun LookTab(icon: ImageVector, title: String, selected: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val tint = Color.White.copy(alpha = if (selected) 1f else 0.55f)
    Row(modifier.height(30.dp).clip(CircleShape).clickable(onClick = onClick).testTag(tag),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
private fun GlassChip(icon: ImageVector, title: String, tag: String, onClick: () -> Unit) {
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

/** Photo look before a photo is picked: take one or choose one from the library. */
@Composable
private fun EmptyPhoto(hasCamera: Boolean, onTake: () -> Unit, onChoose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.AddPhotoAlternate, null, tint = TrackstarAccent, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(tr("Add a photo"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(6.dp))
        Text(tr("Your stats and route go on top of it."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
        Spacer(Modifier.height(20.dp))
        if (hasCamera) {
            SourceButton(Icons.Filled.PhotoCamera, tr("Take photo"), "shareImage.takePhoto", onTake)
            Spacer(Modifier.height(10.dp))
        }
        SourceButton(Icons.Filled.PhotoLibrary, tr("Choose from library"), "shareImage.choosePhoto", onChoose)
    }
}

@Composable
private fun SourceButton(icon: ImageVector, title: String, tag: String, onClick: () -> Unit) {
    Row(Modifier.width(220.dp).height(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
        .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable(onClick = onClick).testTag(tag),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
