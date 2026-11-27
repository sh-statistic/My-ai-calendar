package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal enum class CurlAnchor {
    TOP_CORNER,
    MIDDLE_EDGE,
    BOTTOM_CORNER
}

@Stable
class PageCurlState(
    initialPage: Int,
    internal val pageCount: Int,
    private val scope: CoroutineScope
) {
    var currentPage by mutableIntStateOf(initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
        internal set

    var settledPage by mutableIntStateOf(currentPage)
        internal set

    internal var targetPage by mutableIntStateOf(currentPage)
    internal var isCurling by mutableStateOf(false)
    internal var isUserDragging by mutableStateOf(false)
    internal var dragFingerOffset by mutableStateOf(Offset.Zero)
    internal var dragOriginY by mutableStateOf(0f)
    internal var curlAnchor by mutableStateOf(CurlAnchor.MIDDLE_EDGE)
    // True when the edge/corner being dragged starts on the right edge (x = W)
    internal var curlFromRight by mutableStateOf(true)
    internal val fingerAnim = Animatable(Offset.Zero, Offset.VectorConverter)
    internal var isRtlLayout by mutableStateOf(true)
    internal var containerSize by mutableStateOf(IntSize.Zero)
    private var animJob: Job? = null

    fun scrollToPage(page: Int) {
        val clamped = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        animJob?.cancel()
        isUserDragging = false
        isCurling = false
        currentPage = clamped
        targetPage = clamped
        settledPage = clamped
    }

    suspend fun animateScrollToPage(page: Int) {
        val clamped = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (clamped == currentPage && !isCurling) return
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        if (w <= 1f || h <= 1f) {
            scrollToPage(clamped)
            return
        }
        val goingForward = clamped > currentPage
        val fromRight = if (isRtlLayout) !goingForward else goingForward
        animJob?.cancel()
        targetPage = clamped
        curlFromRight = fromRight
        curlAnchor = CurlAnchor.BOTTOM_CORNER
        dragOriginY = h
        val startCorner = if (fromRight) Offset(w, h) else Offset(0f, h)
        val endCorner = if (fromRight) Offset(-w * 0.95f, h * 0.88f) else Offset(w * 1.95f, h * 0.88f)
        isUserDragging = false
        fingerAnim.snapTo(startCorner)
        isCurling = true
        try {
            fingerAnim.animateTo(
                targetValue = endCorner,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
            currentPage = clamped
            settledPage = clamped
        } finally {
            isCurling = false
        }
    }

    internal fun launchSnapAnimation(
        completeTurn: Boolean,
        nextPage: Int,
        startFrom: Offset,
        endTarget: Offset,
        velocityBoostMs: Int = 260
    ) {
        animJob?.cancel()
        animJob = scope.launch {
            try {
                fingerAnim.snapTo(startFrom)
                isUserDragging = false
                fingerAnim.animateTo(
                    targetValue = endTarget,
                    animationSpec = tween(
                        durationMillis = velocityBoostMs.coerceIn(160, 360),
                        easing = FastOutSlowInEasing
                    )
                )
                if (completeTurn) {
                    currentPage = nextPage
                    settledPage = nextPage
                }
            } catch (_: CancellationException) {
            } finally {
                isUserDragging = false
                isCurling = false
            }
        }
    }

    internal fun cancelAnimation() {
        animJob?.cancel()
    }
}

@Composable
fun rememberPageCurlState(
    initialPage: Int,
    pageCount: Int
): PageCurlState {
    val scope = rememberCoroutineScope()
    return remember(pageCount) {
        PageCurlState(
            initialPage = initialPage,
            pageCount = pageCount,
            scope = scope
        )
    }
}

private data class CurlGeometry(
    val unfoldedPoly: List<Offset>,
    val curlBackPoly: List<Offset>,
    val foldMid: Offset,
    val foldNormal: Offset, // Unit vector pointing from unfolded side toward original edge/corner
    val foldStart: Offset,
    val foldEnd: Offset
)

/**
 * Computes exact 2D paper-curl geometry using Sutherland-Hodgman polygon clipping
 * against the perpendicular bisector of (anchorOrigin -> clampedFinger).
 *
 * - When anchor is TOP_CORNER or BOTTOM_CORNER, the corner curls diagonally toward the finger.
 * - When anchor is MIDDLE_EDGE, the entire vertical edge of the page folds naturally like turning
 *   a book page from its middle, without artificially lifting only the bottom corner.
 */
private fun computeCurlGeometry(
    width: Float,
    height: Float,
    finger: Offset,
    fromRight: Boolean,
    anchor: CurlAnchor,
    originY: Float
): CurlGeometry? {
    if (width <= 1f || height <= 1f) return null

    val cx = if (fromRight) width else 0f
    val cy = when (anchor) {
        CurlAnchor.TOP_CORNER -> 0f
        CurlAnchor.BOTTOM_CORNER -> height
        CurlAnchor.MIDDLE_EDGE -> originY.coerceIn(height * 0.25f, height * 0.75f)
    }
    val spineX = if (fromRight) 0f else width

    var px = finger.x
    var py = finger.y

    if (anchor == CurlAnchor.MIDDLE_EDGE) {
        // Keep the fold mostly vertical with only subtle tilt if the user moves vertically,
        // so dragging from the middle of the page curls the whole sheet naturally.
        val dyOffset = (finger.y - cy) * 0.14f
        py = cy + dyOffset
        px = if (fromRight) px.coerceIn(-width, width - 1.5f) else px.coerceIn(1.5f, width * 2f)
    } else {
        // Clamp finger position to physical paper constraints around the spine hinges
        val spineCornerSameY = Offset(spineX, cy)
        val spineCornerOppY = Offset(spineX, if (anchor == CurlAnchor.TOP_CORNER) height else 0f)

        val d1x = px - spineCornerSameY.x
        val d1y = py - spineCornerSameY.y
        val dist1 = hypot(d1x, d1y)
        if (dist1 > width && dist1 > 0.001f) {
            val scale = width / dist1
            px = spineCornerSameY.x + d1x * scale
            py = spineCornerSameY.y + d1y * scale
        }

        val maxDiag = hypot(width, height)
        val d2x = px - spineCornerOppY.x
        val d2y = py - spineCornerOppY.y
        val dist2 = hypot(d2x, d2y)
        if (dist2 > maxDiag && dist2 > 0.001f) {
            val scale = maxDiag / dist2
            px = spineCornerOppY.x + d2x * scale
            py = spineCornerOppY.y + d2y * scale
        }
    }

    val dx = cx - px
    val dy = cy - py
    val distCP = hypot(dx, dy)
    if (distCP < 1.5f) return null

    // Midpoint M and unit normal n pointing from unfolded side toward original edge/corner
    val mx = (cx + px) * 0.5f
    val my = (cy + py) * 0.5f
    val nx = dx / distCP
    val ny = dy / distCP

    fun signedDist(pt: Offset): Float = (pt.x - mx) * nx + (pt.y - my) * ny

    val pageRect = listOf(
        Offset(0f, 0f),
        Offset(width, 0f),
        Offset(width, height),
        Offset(0f, height)
    )

    val unfolded = ArrayList<Offset>(6)
    val folded = ArrayList<Offset>(6)
    val foldIntersections = ArrayList<Offset>(2)

    for (i in pageRect.indices) {
        val a = pageRect[i]
        val b = pageRect[(i + 1) % pageRect.size]
        val da = signedDist(a)
        val db = signedDist(b)

        if (da <= 0f) unfolded.add(a)
        if (da >= 0f) folded.add(a)

        if ((da < 0f && db > 0f) || (da > 0f && db < 0f)) {
            val t = da / (da - db)
            val inter = Offset(
                x = a.x + t * (b.x - a.x),
                y = a.y + t * (b.y - a.y)
            )
            unfolded.add(inter)
            folded.add(inter)
            foldIntersections.add(inter)
        }
    }

    if (unfolded.size < 3 || folded.size < 3) return null

    // Reflect every point of the folded polygon across the fold line
    val curlBack = folded.map { pt ->
        val sd = signedDist(pt)
        Offset(
            x = pt.x - 2f * sd * nx,
            y = pt.y - 2f * sd * ny
        )
    }

    val fStart = foldIntersections.getOrNull(0) ?: Offset(mx, my)
    val fEnd = foldIntersections.getOrNull(1) ?: Offset(mx, my)

    return CurlGeometry(
        unfoldedPoly = unfolded,
        curlBackPoly = curlBack,
        foldMid = Offset(mx, my),
        foldNormal = Offset(nx, ny),
        foldStart = fStart,
        foldEnd = fEnd
    )
}

@Composable
fun PageCurlPager(
    state: PageCurlState,
    modifier: Modifier = Modifier,
    pageContent: @Composable (page: Int) -> Unit
) {
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    state.isRtlLayout = isRtl

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { state.containerSize = it }
            .pointerInput(isRtl, state) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    if (w <= 1f || h <= 1f) return@awaitEachGesture

                    val startPos = down.position
                    val inBottomRight = startPos.x > w * 0.78f && startPos.y > h * 0.72f
                    val inBottomLeft = startPos.x < w * 0.22f && startPos.y > h * 0.72f
                    val inTopRight = startPos.x > w * 0.78f && startPos.y < h * 0.28f
                    val inTopLeft = startPos.x < w * 0.22f && startPos.y < h * 0.28f

                    var dragging = false
                    var dragFromRight = true
                    var anchor = CurlAnchor.MIDDLE_EDGE
                    var nextPage = state.currentPage
                    var lastPos = startPos
                    var lastDeltaX = 0f

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                val finger = state.dragFingerOffset
                                val draggedDist = if (dragFromRight) w - finger.x else finger.x
                                val shouldComplete = (draggedDist > w * 0.28f) ||
                                    (dragFromRight && lastDeltaX < -18f) ||
                                    (!dragFromRight && lastDeltaX > 18f)

                                val targetY = when (anchor) {
                                    CurlAnchor.TOP_CORNER -> 0f
                                    CurlAnchor.BOTTOM_CORNER -> h
                                    CurlAnchor.MIDDLE_EDGE -> state.dragOriginY
                                }
                                val endTarget = if (shouldComplete) {
                                    if (dragFromRight) Offset(-w * 0.98f, targetY) else Offset(w * 1.98f, targetY)
                                } else {
                                    if (dragFromRight) Offset(w, targetY) else Offset(0f, targetY)
                                }
                                state.launchSnapAnimation(
                                    completeTurn = shouldComplete,
                                    nextPage = nextPage,
                                    startFrom = finger,
                                    endTarget = endTarget,
                                    velocityBoostMs = if (shouldComplete) 240 else 220
                                )
                            }
                            break
                        }

                        val curPos = change.position
                        val totalDx = curPos.x - startPos.x
                        val totalDy = curPos.y - startPos.y

                        if (!dragging) {
                            val dist = hypot(totalDx, totalDy)
                            val horizontalIntent = abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 0.75f
                            val rightCornerPull = (inBottomRight || inTopRight) && totalDx < -touchSlop * 0.5f && dist > touchSlop * 0.65f
                            val leftCornerPull = (inBottomLeft || inTopLeft) && totalDx > touchSlop * 0.5f && dist > touchSlop * 0.65f
                            val cornerIntent = rightCornerPull || leftCornerPull

                            if (horizontalIntent || cornerIntent) {
                                dragFromRight = when {
                                    rightCornerPull -> true
                                    leftCornerPull -> false
                                    else -> totalDx < 0f
                                }

                                // Determine anchor strictly from where the user placed their finger vertically
                                anchor = when {
                                    startPos.y < h * 0.28f -> CurlAnchor.TOP_CORNER
                                    startPos.y > h * 0.72f -> CurlAnchor.BOTTOM_CORNER
                                    else -> CurlAnchor.MIDDLE_EDGE
                                }

                                val deltaPage = if (isRtl) {
                                    if (dragFromRight) -1 else +1
                                } else {
                                    if (dragFromRight) +1 else -1
                                }
                                val candidatePage = state.currentPage + deltaPage
                                if (candidatePage !in 0 until state.pageCount) {
                                    break
                                }

                                state.cancelAnimation()
                                dragging = true
                                nextPage = candidatePage
                                state.targetPage = nextPage
                                state.curlFromRight = dragFromRight
                                state.curlAnchor = anchor
                                state.dragOriginY = startPos.y.coerceIn(h * 0.25f, h * 0.75f)

                                val initialX = if (dragFromRight) {
                                    (w - abs(totalDx).coerceAtLeast(4f)).coerceAtMost(w - 2f)
                                } else {
                                    abs(totalDx).coerceAtLeast(4f).coerceAtLeast(2f)
                                }
                                val initialY = if (anchor == CurlAnchor.MIDDLE_EDGE) {
                                    state.dragOriginY
                                } else {
                                    curPos.y.coerceIn(0f, h)
                                }
                                state.dragFingerOffset = Offset(initialX, initialY)
                                state.isUserDragging = true
                                state.isCurling = true
                                change.consume()
                            }
                        } else {
                            lastDeltaX = curPos.x - lastPos.x
                            lastPos = curPos
                            change.consume()

                            // Map finger drag relative to the start point when dragging from middle/anywhere,
                            // or directly to finger X when grabbing near the edge.
                            val nearStartEdge = (dragFromRight && startPos.x > w * 0.72f) ||
                                (!dragFromRight && startPos.x < w * 0.28f)
                            val mappedX = if (nearStartEdge) {
                                if (dragFromRight) curPos.x.coerceAtMost(w - 2f) else curPos.x.coerceAtLeast(2f)
                            } else {
                                // Smooth 1:1 follow from the edge based on horizontal drag distance
                                val travelX = curPos.x - startPos.x
                                if (dragFromRight) {
                                    (w + travelX * 1.15f).coerceAtMost(w - 2f)
                                } else {
                                    (travelX * 1.15f).coerceAtLeast(2f)
                                }
                            }

                            val mappedY = when (anchor) {
                                CurlAnchor.TOP_CORNER -> curPos.y.coerceIn(0f, h * 0.85f)
                                CurlAnchor.BOTTOM_CORNER -> curPos.y.coerceIn(h * 0.15f, h)
                                CurlAnchor.MIDDLE_EDGE -> curPos.y.coerceIn(h * 0.10f, h * 0.90f)
                            }
                            state.dragFingerOffset = Offset(mappedX, mappedY)
                        }
                    }
                }
            }
    ) {
        val w = state.containerSize.width.toFloat()
        val h = state.containerSize.height.toFloat()

        val activeFinger = if (state.isUserDragging) state.dragFingerOffset else state.fingerAnim.value
        val curlGeom = if (state.isCurling && w > 1f && h > 1f) {
            computeCurlGeometry(
                width = w,
                height = h,
                finger = activeFinger,
                fromRight = state.curlFromRight,
                anchor = state.curlAnchor,
                originY = state.dragOriginY
            )
        } else {
            null
        }

        // 1. Underneath Page (only composed/rendered while curling)
        if (state.isCurling && state.targetPage != state.currentPage) {
            Box(modifier = Modifier.fillMaxSize()) {
                pageContent(state.targetPage)
            }

            // Soft drop shadow cast by the lifted sheet onto the underneath page
            if (curlGeom != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val nx = curlGeom.foldNormal.x
                    val ny = curlGeom.foldNormal.y
                    val shadowSpan = min(size.width * 0.16f, 110f)
                    val start = curlGeom.foldMid
                    val end = Offset(start.x + nx * shadowSpan, start.y + ny * shadowSpan)

                    val shadowPath = Path().apply {
                        curlGeom.curlBackPoly.forEachIndexed { idx, pt ->
                            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                        }
                        close()
                    }
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            start = start,
                            end = end
                        )
                    )
                    drawPath(
                        path = shadowPath,
                        color = Color.Black.copy(alpha = 0.14f)
                    )
                }
            }
        }

        // 2. Current Top Page (clipped to unfolded polygon when curling)
        val unfoldedClipShape = remember(curlGeom) {
            if (curlGeom == null) null
            else GenericShape { _, _ ->
                curlGeom.unfoldedPoly.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                close()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (unfoldedClipShape != null) Modifier.clip(unfoldedClipShape) else Modifier
                )
        ) {
            pageContent(state.currentPage)
        }

        // 3. Opaque White Paper Backside Flap + 3D Cylinder Shading + Edge Thickness
        if (curlGeom != null) {
            // Solid opaque white paper backside (not translucent/glassy)
            val opaquePaperWhite = if (isDarkTheme) Color(0xFFF3F4F6) else Color(0xFFFFFFFF)
            val edgeStrokeColor = Color(0xFFD1D5DB)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val curlBackPath = Path().apply {
                    curlGeom.curlBackPoly.forEachIndexed { idx, pt ->
                        if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                    close()
                }

                // 100% opaque white paper back
                drawPath(
                    path = curlBackPath,
                    color = opaquePaperWhite
                )

                val mx = curlGeom.foldMid.x
                val my = curlGeom.foldMid.y
                val nx = curlGeom.foldNormal.x
                val ny = curlGeom.foldNormal.y

                // 3D cylindrical curl lighting perpendicular to the fold line (toward -normal)
                val curlExtent = max(
                    curlGeom.curlBackPoly.maxOf { pt ->
                        abs((pt.x - mx) * nx + (pt.y - my) * ny)
                    },
                    24f
                )
                val cylSpan = min(curlExtent, 150f)
                val cylStart = Offset(mx, my)
                val cylEnd = Offset(mx - nx * cylSpan, my - ny * cylSpan)

                // Realistic paper roll shadow & specular highlight on the white backside
                drawPath(
                    path = curlBackPath,
                    brush = Brush.linearGradient(
                        0.00f to Color.Black.copy(alpha = 0.26f),
                        0.16f to Color.White.copy(alpha = 0.65f),
                        0.42f to Color(0xFFE5E7EB).copy(alpha = 0.35f),
                        1.00f to Color.Black.copy(alpha = 0.08f),
                        start = cylStart,
                        end = cylEnd
                    )
                )

                // Crisp paper edge thickness highlight/stroke on the curled flap
                drawPath(
                    path = curlBackPath,
                    color = edgeStrokeColor,
                    style = Stroke(width = 2.4f)
                )
            }
        }
    }
}
