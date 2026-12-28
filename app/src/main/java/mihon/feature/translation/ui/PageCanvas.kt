package mihon.feature.translation.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import ca.mpreg.imagedecoder.ImageDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/** Where a page is on the screen. */
internal data class PageTransform(val scale: Float = 0f, val offset: Offset = Offset.Zero) {

    fun toScreen(x: Float, y: Float) = Offset(x * scale + offset.x, y * scale + offset.y)

    fun toPage(position: Offset) = (position - offset) / scale
}

/**
 * Shows a page that can be zoomed and moved, with [drawOverlay] on top. With [boxColor], a finger draws a box instead
 * of moving the page.
 *
 * @param version changes when the image's file was written again.
 * @param onTap gets the position in page pixels.
 * @param onBox gets the drawn box in page pixels.
 */
@Composable
internal fun PageCanvas(
    file: String,
    version: Long,
    pageSize: Size,
    modifier: Modifier = Modifier,
    boxColor: Color? = null,
    onTap: (Offset) -> Unit = {},
    onBox: (Rect) -> Unit = {},
    drawOverlay: DrawScope.(PageTransform) -> Unit = {},
) {
    val tiles by produceState(emptyList<PageTile>(), file, version) {
        value = loadTiles(File(file))
    }
    var viewSize by remember { mutableStateOf(Size.Zero) }
    var fitScale by remember { mutableFloatStateOf(0f) }
    var transform by remember { mutableStateOf(PageTransform()) }
    var box by remember { mutableStateOf<Rect?>(null) }

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnBox by rememberUpdatedState(onBox)

    /** Keeps the page centered where it's smaller than the view, and without a gap where it's larger. */
    fun moveTo(scale: Float, offset: Offset) {
        val shown = pageSize * scale
        fun bound(position: Float, view: Float, page: Float) =
            if (page <= view) (view - page) / 2 else position.coerceIn(view - page, 0f)
        transform = PageTransform(
            scale = scale,
            offset = Offset(
                x = bound(offset.x, viewSize.width, shown.width),
                y = bound(offset.y, viewSize.height, shown.height),
            ),
        )
    }

    fun zoom(centroid: Offset, factor: Float, pan: Offset = Offset.Zero) {
        val scale = (transform.scale * factor).coerceIn(fitScale, maxOf(fitScale, MAX_SCALE))
        moveTo(scale, centroid + pan - (centroid - transform.offset) * (scale / transform.scale))
    }

    val isDrawingBoxes = boxColor != null
    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { size ->
                viewSize = size.toSize()
                fitScale = minOf(viewSize.width / pageSize.width, viewSize.height / pageSize.height)
                // A long strip would be too thin to make anything out
                val fitWidthScale = viewSize.width / pageSize.width
                val isLongStrip = fitWidthScale > fitScale * LONG_STRIP_RATIO
                moveTo(if (isLongStrip) fitWidthScale else fitScale, Offset.Zero)
            }
            .pointerInput(isDrawingBoxes) {
                if (isDrawingBoxes) return@pointerInput
                detectTapGestures(
                    onTap = { currentOnTap(transform.toPage(it)) },
                    onDoubleTap = {
                        if (transform.scale > fitScale * 1.05f) {
                            moveTo(fitScale, Offset.Zero)
                        } else {
                            zoom(it, DOUBLE_TAP_ZOOM)
                        }
                    },
                )
            }
            .pointerInput(isDrawingBoxes) {
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false).position
                    var isMoving = false
                    var isBox = isDrawingBoxes
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        when {
                            fingers > 1 -> {
                                isBox = false
                                isMoving = true
                                box = null
                                zoom(
                                    centroid = event.calculateCentroid(useCurrent = false),
                                    factor = event.calculateZoom(),
                                    pan = event.calculatePan(),
                                )
                            }
                            fingers == 1 && isBox -> {
                                val position = event.changes.first { it.pressed }.position
                                box = Rect(
                                    left = minOf(start.x, position.x),
                                    top = minOf(start.y, position.y),
                                    right = maxOf(start.x, position.x),
                                    bottom = maxOf(start.y, position.y),
                                )
                                isMoving = true
                            }
                            fingers == 1 && !isDrawingBoxes -> {
                                val moved = (event.changes.first().position - start).getDistance()
                                if (moved > viewConfiguration.touchSlop) isMoving = true
                                if (isMoving) moveTo(transform.scale, transform.offset + event.calculatePan())
                            }
                        }
                        if (isMoving) event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })

                    box?.let {
                        val drawn = Rect(transform.toPage(it.topLeft), transform.toPage(it.bottomRight))
                            .intersect(Rect(Offset.Zero, pageSize))
                        if (drawn.width >= MIN_BOX_SIZE && drawn.height >= MIN_BOX_SIZE) currentOnBox(drawn)
                    }
                    box = null
                }
            },
    ) {
        tiles.forEach { drawTile(it, pageSize, transform) }
        drawOverlay(transform)
        val drawnBox = box
        if (drawnBox != null && boxColor != null) {
            drawRect(boxColor.copy(alpha = 0.18f), drawnBox.topLeft, drawnBox.size)
            drawRect(boxColor, drawnBox.topLeft, drawnBox.size, style = Stroke(2.dp.toPx()))
        }
    }
}

private fun DrawScope.drawTile(tile: PageTile, pageSize: Size, transform: PageTransform) {
    val start = transform.toScreen(tile.bounds.left * pageSize.width, tile.bounds.top * pageSize.height)
    val end = transform.toScreen(tile.bounds.right * pageSize.width, tile.bounds.bottom * pageSize.height)
    if (end.x < 0 || end.y < 0 || start.x > size.width || start.y > size.height) return
    // Rounded edges rather than sizes, so there's no seam between tiles
    val left = start.x.roundToInt()
    val top = start.y.roundToInt()
    drawImage(
        image = tile.image,
        dstOffset = IntOffset(left, top),
        dstSize = IntSize(end.x.roundToInt() - left, end.y.roundToInt() - top),
        filterQuality = FilterQuality.Medium,
    )
}

/** Part of a page, as long pages are larger than what can be drawn at once. */
private class PageTile(
    val image: ImageBitmap,
    /** As fractions of the page. */
    val bounds: Rect,
)

private suspend fun loadTiles(file: File): List<PageTile> = withContext(Dispatchers.IO) {
    val bitmap = try {
        file.inputStream().use { input ->
            ImageDecoder.open(input).use { decoder ->
                var sampleSize = 1
                while (decoder.width.toLong() * decoder.height / (sampleSize * sampleSize) > MAX_PIXELS) sampleSize *= 2
                decoder.decodeToBitmap(null, sampleSize)
            }
        }
    } catch (e: IOException) {
        logcat(LogPriority.ERROR, e) { "Couldn't show $file" }
        return@withContext emptyList()
    }
    val tiles = (0..<bitmap.height step TILE_SIZE).flatMap { top ->
        (0..<bitmap.width step TILE_SIZE).map { left ->
            val width = minOf(TILE_SIZE, bitmap.width - left)
            val height = minOf(TILE_SIZE, bitmap.height - top)
            PageTile(
                image = Bitmap.createBitmap(bitmap, left, top, width, height).asImageBitmap(),
                bounds = Rect(
                    left = left.toFloat() / bitmap.width,
                    top = top.toFloat() / bitmap.height,
                    right = (left + width).toFloat() / bitmap.width,
                    bottom = (top + height).toFloat() / bitmap.height,
                ),
            )
        }
    }
    // A single tile may be the bitmap itself
    if (tiles.size > 1) bitmap.recycle()
    tiles
}

private const val MAX_SCALE = 12f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val LONG_STRIP_RATIO = 3
private const val MIN_BOX_SIZE = 8
private const val TILE_SIZE = 2048
private const val MAX_PIXELS = 16_000_000L
