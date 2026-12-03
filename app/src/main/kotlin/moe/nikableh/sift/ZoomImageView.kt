package moe.nikableh.sift

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Covers the whole screen. The image starts out fitted to its slot, the room the header and the
 * folder buttons leave, where a horizontal swipe pages to the neighbour and reports prev or next.
 * A tap spreads it over the screen on black, the way Telegram opens a photo from a message, and so
 * does a pinch, which zooms while it opens. Only there does double tap zoom, and dragging it up or
 * down at 1x sends it back to its slot. A video's still frame does all the same, and [onPlace]
 * lets the picture laid over it follow.
 *
 * The timing of the animations, the 3x double tap and the drag past an edge copy Telegram's photo
 * viewer. The fling does not, see [onFling]
 */
@SuppressLint("ViewConstructor")
class ZoomImageView(ctx: Context) : View(ctx) {
    /** +1 for next, -1 for previous. */
    var onSwipe: ((Int) -> Unit)? = null

    /** Fired once per image when the user first zooms in, to fetch a sharper bitmap. */
    var onZoomIn: (() -> Unit)? = null

    /** A single tap on the open image, reported once it can no longer turn into a double tap. */
    var onTap: (() -> Unit)? = null

    /**
     * Where the current page is drawn, whenever that changes, or an empty rect with nothing drawn.
     * The video picture laid over the page follows it. Valid only during the call
     */
    var onPlace: ((RectF) -> Unit)? = null

    /** Fired when a swipe makes the neighbour the current page, before [onSwipe]. */
    var onTurn: (() -> Unit)? = null

    /** True from the moment the image leaves its slot until it is back. Meanwhile it draws over the rest of the screen and takes every touch */
    var onRaise: ((Boolean) -> Unit)? = null

    /** True once the image is opening or open, false as soon as it starts back to its slot. */
    var onOpen: ((Boolean) -> Unit)? = null

    /** The black drawn over the rest of the screen, from 0 to 1, whenever it changes. */
    var onScrim: ((Float) -> Unit)? = null

    /**
     * For a viewer that opens over a list, where the slot is only the thumbnail it grows out of.
     * A sideways swipe pages while the image is open, and a page with nothing to show stays open
     */
    var gallery = false

    /** The thumbnail's corner radius in a [gallery], which the image rounds to as it lands. */
    var slotCorner = 0f

    private var bitmap: Bitmap? = null
    private var prev: Bitmap? = null
    private var next: Bitmap? = null

    /** Drawn in place of [bitmap], which is its first frame. */
    private var animation: AnimatedImageDrawable? = null
    private var canPrev = false
    private var canNext = false
    private var key: String? = null

    /** 0 with the image in its slot, 1 with it spread over the screen. */
    private var spread = 0f
        set(value) {
            field = value
            reframe()
        }

    /** In a [gallery], 1 with the image filling the frame the way the list crops the thumbnail, 0 with it fitted. */
    private var crop = 1f

    /** 1 fits the image to [frame]. More than that only happens with the image spread over the screen. */
    private var zoom = 1f

    /** Offset of the image's centre from the centre of [frame]. */
    private var panX = 0f
    private var panY = 0f

    /** How far the pan may go either way, as [rest] left it. */
    private var maxX = 0f
    private var maxY = 0f

    /** Offset of the current page from rest. The neighbours sit one page to either side of it. */
    private var dragX = 0f
    private var downDragX = 0f
    private var flingDir = 0
    private var settle: ValueAnimator? = null
    private var glide: ValueAnimator? = null
    private var closing = false
    private val scroller = OverScroller(ctx)
    private var raised = false
    private var opened = false
    private var lastX = 0f
    private var lastY = 0f
    private var tracking = false

    /** Whether this touch turns pages while the image is open. Decided by its first move, so it never closes the image too */
    private var paging = false

    /** Where the drag that closes the image is measured from, and whether this touch may still become one. */
    private var downX = 0f
    private var downY = 0f
    private var canDismiss = false
    private var dismissing = false
    private var speed: VelocityTracker? = null

    /** Whether the drag in progress would turn the page or close the image if let go now. */
    private var pastCommit = false

    /** True from the tap that opened the image until the next finger comes down. */
    private var openTap = false

    /** True while a glide runs that only brings an image at 1x to rest, open: the opening itself, and the return from a drag that fell short. */
    private var settling = false

    /** True while a glide runs that a pinch in the slot started. It only spreads the image, and the pinch keeps the zoom and the pan */
    private var pinchOpening = false

    /** The pinch's focus at its last step. */
    private var pinchX = 0f
    private var pinchY = 0f
    private var zoomReported = false
    private val slot = RectF()

    /** The room the image is centred in. It grows from the slot to the whole view with [spread]. */
    private val frame = RectF()

    /** Where the current page was drawn last, as [onPlace] reported it. */
    private val placed = RectF()
    private var scrim = 0f
    private val clip = RectF()
    private val clipPath = Path()
    private val drawMatrix = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val gap = 16 * resources.displayMetrics.density
    private val bounce = (BOUNCE_DP * resources.displayMetrics.density).roundToInt()

    val isZoomed get() = zoom > 1.01f

    /** True while the image is out of its slot, see [onRaise]. */
    val isRaised get() = raised

    /** Where the current page was drawn last, empty with nothing drawn. */
    val drawnPage: RectF get() = placed

    private val page get() = frame.width() + gap

    /**
     * Shows [b] for the photo [newKey], with its neighbours ready to slide in. A new bitmap for the
     * same photo keeps zoom and pan. A new photo arriving as the bitmap already on screen is the
     * echo of a swipe this view turned itself, so the slide carries on. [animation] plays on the
     * current page in place of [b].
     */
    fun show(
        newKey: String?,
        b: Bitmap?,
        prev: Bitmap?,
        next: Bitmap?,
        canPrev: Boolean,
        canNext: Boolean,
        animation: AnimatedImageDrawable?,
    ) {
        this.prev = prev
        this.next = next
        this.canPrev = canPrev
        this.canNext = canNext
        val samePhoto = newKey == key
        key = newKey
        if (b !== bitmap) setImage(b, keepView = samePhoto && b != null)
        play(animation)
        invalidate()
    }

    private fun play(new: AnimatedImageDrawable?) {
        if (new === animation) return
        animation?.stop()
        animation?.callback = null
        animation = new
        new?.callback = this
        new?.start()
    }

    override fun verifyDrawable(who: Drawable) = who === animation || super.verifyDrawable(who)

    /** [keepView] swaps in a sharper bitmap of the same photo without resetting zoom and pan. */
    fun setImage(b: Bitmap?, keepView: Boolean = false) {
        bitmap = b
        matchHdr()
        if (!keepView) {
            settle?.cancel()
            dragX = 0f
            unzoom()
            // Nothing to show, and whatever stands in for it is under this view
            if (b == null && !gallery) {
                spread = 0f
                setOpened(false)
                raise()
            }
        }
        invalidate()
    }

    /** Where the image sits while it isn't spread over the screen, in this view's coordinates. */
    fun setSlot(left: Float, top: Float, right: Float, bottom: Float) {
        if (slot.left == left && slot.top == top && slot.right == right && slot.bottom == bottom) return
        slot.set(left, top, right, bottom)
        refit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = refit()

    /** The screen changed shape under the image, which may now rest somewhere it no longer can. */
    private fun refit() {
        glide?.end()
        scroller.forceFinished(true)
        reframe()
        if (isZoomed) clampPan()
        invalidate()
    }

    private fun reframe() {
        frame.set(
            slot.left * (1f - spread),
            slot.top * (1f - spread),
            slot.right + (width - slot.right) * spread,
            slot.bottom + (height - slot.bottom) * spread,
        )
    }

    /** Spreads the image over the screen. [evenEmpty] opens the black alone when there is no image to show. */
    fun open(evenEmpty: Boolean = false) {
        if ((bitmap == null && !evenEmpty) || glide != null || spread != 0f) return
        glideTo(1f, 1f, 0f, 0f)
    }

    /** Returns the image to its slot from wherever it is. Safe to call over and over. */
    fun close() {
        if (closing || (spread == 0f && glide == null)) return
        glideTo(0f, 1f, 0f, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        if (slot.isEmpty) return
        fling()
        val count = canvas.save()
        var black = 0f
        if (raised) {
            // As in Telegram, what is underneath shows through while the image is dragged away, up to half
            val reach = width / 4f
            val held = if (zoom == 1f) max(0.5f, 1f - min(abs(panY), reach) / reach) else 1f
            black = spread * held
            canvas.drawColor(Color.argb((black * 255).roundToInt(), 0, 0, 0))
        } else if (!gallery) {
            canvas.clipRect(slot)
        }
        if (black != scrim) {
            scrim = black
            onScrim?.invoke(black)
        }
        if (gallery && spread < 1f) clipToThumbnail(canvas)
        if (dragX > 0f) drawPage(canvas, prev, dragX - page)
        if (dragX < 0f) drawPage(canvas, next, dragX + page)
        drawPage(canvas, bitmap, dragX, zoom, panX, panY, animation)
        canvas.restoreToCount(count)
        place()
    }

    /**
     * Reports the current page from the draw itself, because a fling moves it here and nowhere
     * else. The picture laid over it moves in the same frame
     */
    private fun place() {
        val b = bitmap
        if (b == null) {
            if (placed.isEmpty) return
            placed.setEmpty()
        } else {
            pageRect(b, clip)
            if (placed == clip) return
            placed.set(clip)
        }
        onPlace?.invoke(placed)
    }

    private fun pageRect(b: Bitmap, out: RectF) {
        val scale = fitScale(b) * zoom
        val left = frame.centerX() - b.width * scale / 2f + panX + dragX
        val top = frame.centerY() - b.height * scale / 2f + panY
        out.set(left, top, left + b.width * scale, top + b.height * scale)
    }

    /**
     * Crops the image to the frame, which follows the drag, with corners that round as it shrinks.
     * Back in the slot it is drawn as the list draws the thumbnail, so swapping the two shows no seam
     */
    private fun clipToThumbnail(canvas: Canvas) {
        val b = bitmap ?: return
        pageRect(b, clip)
        // The frame grows with the zoom as the image does, or a zoomed close would crop it to the screen it is leaving
        val halfW = frame.width() * zoom / 2f
        val halfH = frame.height() * zoom / 2f
        val cx = frame.centerX() + panX + dragX
        val cy = frame.centerY() + panY
        clip.intersect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        val r = slotCorner * (1f - spread)
        clipPath.rewind()
        clipPath.addRoundRect(clip, r, r, Path.Direction.CW)
        canvas.clipPath(clipPath)
    }

    private fun drawPage(
        canvas: Canvas,
        b: Bitmap?,
        dx: Float,
        zoom: Float = 1f,
        panX: Float = 0f,
        panY: Float = 0f,
        animation: Drawable? = null,
    ) {
        if (b == null) return
        val scale = fitScale(b) * zoom
        drawMatrix.setScale(scale, scale)
        drawMatrix.postTranslate(
            frame.centerX() - b.width * scale / 2f + panX + dx,
            frame.centerY() - b.height * scale / 2f + panY,
        )
        if (animation == null) {
            canvas.drawBitmap(b, drawMatrix, paint)
            return
        }
        // The still's size, so zoom and pan limits worked out from the still hold for this too
        animation.setBounds(0, 0, b.width, b.height)
        val count = canvas.save()
        canvas.concat(drawMatrix)
        animation.draw(canvas)
        canvas.restoreToCount(count)
    }

    /** Makes the neighbour the current page without moving anything on screen. */
    private fun turn(dir: Int) {
        onTurn?.invoke()
        play(null)
        val old = bitmap
        if (dir > 0) {
            bitmap = next
            prev = old
            next = null
        } else {
            bitmap = prev
            next = old
            prev = null
        }
        matchHdr()
        dragX += dir * page
        unzoom()
    }

    /**
     * Back to 1x at once, wherever the image is. Also stops a zoom or a fling in flight, which would
     * otherwise carry on into the next photo
     */
    private fun unzoom() {
        glide?.end()
        scroller.forceFinished(true)
        zoom = 1f
        panX = 0f
        panY = 0f
        dismissing = false
        canDismiss = false
        zoomReported = false
        raise()
    }

    /** Slides the current page to rest. A touch cancels it and takes over from where it stopped. */
    private fun settle() {
        settle?.cancel()
        val from = dragX
        if (from == 0f) return
        settle = ValueAnimator.ofFloat(from, 0f).apply {
            duration = (SETTLE_MS * abs(from) / page).coerceIn(60f, SETTLE_MS).toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                dragX = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        matchHdr()
    }

    override fun onDetachedFromWindow() {
        settle?.cancel()
        glide?.end()
        scroller.forceFinished(true)
        matchHdr(allowed = false)
        super.onDetachedFromWindow()
    }

    /**
     * The window draws an Ultra HDR photo's extra brightness only in HDR mode. That mode raises the
     * screen's brightness and can dim the rest of the app, so it lasts only while such a photo is the current page
     */
    private fun matchHdr(allowed: Boolean = true) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val on = allowed && isAttachedToWindow && bitmap?.hasGainmap() == true
        val window = activity()?.window ?: return
        val mode = if (on) ActivityInfo.COLOR_MODE_HDR else ActivityInfo.COLOR_MODE_DEFAULT
        if (window.colorMode != mode) window.colorMode = mode
    }

    private fun activity(): Activity? {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    /**
     * Fits the image to the slot, or to the whole view once spread, and runs straight from one to the
     * other in between so every edge moves in a line. Fitted to [frame] itself, a tall image would
     * grow until it met the screen's sides and then turn back and slide. In a [gallery] it fills
     * instead as far as [crop] says
     */
    private fun fitScale(b: Bitmap): Float {
        val w = width.toFloat()
        val h = height.toFloat()
        val fit = spreadScale(min(slot.width() / b.width, slot.height() / b.height), min(w / b.width, h / b.height))
        if (!gallery || crop == 0f) return fit
        val fill = spreadScale(max(slot.width() / b.width, slot.height() / b.height), max(w / b.width, h / b.height))
        return fit + (fill - fit) * crop
    }

    // Exact at the ends, so the open image's scale never depends on the slot it came from
    private fun spreadScale(inSlot: Float, spreadOut: Float) = when (spread) {
        0f -> inSlot
        1f -> spreadOut
        else -> inSlot + (spreadOut - inSlot) * spread
    }

    /** Works out how far the pan may go at [zoom]. The image covers the view where it can, and sits in the middle where it can't */
    private fun rest(zoom: Float) {
        val b = bitmap ?: return
        val scale = fitScale(b) * zoom
        maxX = max(0f, (b.width * scale - width) / 2f)
        maxY = max(0f, (b.height * scale - height) / 2f)
    }

    private fun clampPan() {
        rest(zoom)
        panX = panX.coerceIn(-maxX, maxX)
        panY = panY.coerceIn(-maxY, maxY)
    }

    private fun raise() {
        val now = spread > 0f || glide != null
        if (now == raised) return
        raised = now
        onRaise?.invoke(now)
    }

    private fun setOpened(now: Boolean) {
        if (now == opened) return
        opened = now
        onOpen?.invoke(now)
    }

    private fun reportZoomIn() {
        if (zoomReported) return
        zoomReported = true
        onZoomIn?.invoke()
    }

    /** Follows a pinch, which holds the image inside its bounds the whole way. */
    private fun zoomTo(target: Float, focusX: Float, focusY: Float, moveX: Float, moveY: Float) {
        val next = target.coerceIn(1f, MAX_ZOOM)
        val cx = focusX - frame.centerX()
        val cy = focusY - frame.centerY()
        val k = next / zoom
        panX = cx - (cx - panX) * k + moveX
        panY = cy - (cy - panY) * k + moveY
        zoom = next
        if (!isZoomed) {
            zoom = 1f
            panX = 0f
            panY = 0f
        } else {
            reportZoomIn()
        }
        clampPan()
        invalidate()
    }

    /**
     * Telegram's animateTo. Every value runs straight to its end, and until they get there the
     * gestures below do nothing, so a drag started meanwhile picks up once it is over. The one
     * exception is the drag that closes the image, which takes the pan away from a glide that is
     * only [settling]
     */
    private fun glideTo(toSpread: Float, toZoom: Float, toX: Float, toY: Float, pinch: Boolean = false) {
        if (spread == toSpread && zoom == toZoom && panX == toX && panY == toY) return
        scroller.forceFinished(true)
        glide?.cancel()
        val fromSpread = spread
        val fromZoom = zoom
        val fromX = panX
        val fromY = panY
        val fromCrop = crop
        val toCrop = if (toSpread == 0f) 1f else 0f
        if (toZoom > fromZoom) reportZoomIn()
        closing = toSpread == 0f
        setOpened(!closing)
        pinchOpening = pinch
        settling = !pinch && toSpread == 1f && toZoom == 1f && fromZoom == 1f
        glide = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = GLIDE_MS
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                val f = it.animatedValue as Float
                // The glide is fastest at its start, so a crop dropped over the whole open would sweep a window across the
                // photo instead of growing it. On the way back it lasts the whole glide, so the photo lands cropped
                val c = if (toCrop < fromCrop) fromCrop + (toCrop - fromCrop) * min(1f, f * 2f) else fromCrop + (toCrop - fromCrop) * f
                if (pinch) {
                    spreadUnderPinch(fromSpread + (toSpread - fromSpread) * f, c)
                    invalidate()
                    return@addUpdateListener
                }
                crop = c
                spread = fromSpread + (toSpread - fromSpread) * f
                zoom = fromZoom + (toZoom - fromZoom) * f
                if (!dismissing) {
                    panX = fromX + (toX - fromX) * f
                    panY = fromY + (toY - fromY) * f
                }
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (glide !== animation) return
                    glide = null
                    closing = false
                    settling = false
                    pinchOpening = false
                    if (pinch) {
                        if (!cancelled) spreadUnderPinch(toSpread, toCrop)
                    } else if (!cancelled) {
                        crop = toCrop
                        spread = toSpread
                        zoom = toZoom
                        if (!dismissing) {
                            panX = toX
                            panY = toY
                        }
                    }
                    raise()
                    invalidate()
                }
            })
        }
        raise()
        glide?.start()
    }

    /** [zoomTo] measures from the frame, which grows as the image opens, so without this the photo would slide out from under the fingers. */
    private fun spreadUnderPinch(to: Float, toCrop: Float) {
        val b = bitmap
        val before = if (b == null) 0f else fitScale(b) * zoom
        if (b == null || before == 0f) {
            crop = toCrop
            spread = to
            return
        }
        val x = (pinchX - frame.centerX() - panX) / before
        val y = (pinchY - frame.centerY() - panY) / before
        crop = toCrop
        spread = to
        val after = fitScale(b) * zoom
        panX = pinchX - frame.centerX() - x * after
        panY = pinchY - frame.centerY() - y * after
        clampPan()
    }

    /** Moves a zoomed image with the finger. Telegram's rules: a third of the speed once past an edge, and no slack to take up first */
    private fun pan(dx: Float, dy: Float) {
        rest(zoom)
        // An image with no room to move along an axis stays where it is on it
        if (maxX == 0f) panX = 0f else panX -= if (abs(panX) > maxX) dx / 3f else dx
        if (maxY == 0f) panY = 0f else panY -= if (abs(panY) > maxY) dy / 3f else dy
        invalidate()
    }

    /**
     * Telegram's drag to close. It starts 30dp into a move that is more than twice as far up or
     * down as it is sideways, and from there the image follows the finger
     */
    private fun dismiss(event: MotionEvent) {
        if (!dismissing) {
            val dx = abs(event.x - downX)
            val dy = abs(event.y - downY)
            if (dy < DISMISS_START_DP * resources.displayMetrics.density || dy / 2f <= dx) return
            dismissing = true
            // Counted from here, so the image doesn't jump by the distance it took to tell. An image
            // caught on its way back to the middle carries on from where it was
            downY = event.y - panY
        }
        panY = event.y - downY
        invalidate()
    }

    /** A hard flick closes short of the distance, as long as it goes the way the drag went. */
    private fun flickedAway(): Boolean {
        val speed = speed ?: return false
        speed.computeCurrentVelocity(1000)
        val vx = speed.xVelocity
        val vy = speed.yVelocity
        return abs(vy) > DISMISS_FLICK_DP * resources.displayMetrics.density && abs(vy) > abs(vx) * 2f && vy * panY > 0f
    }

    /** A zoomed image let go past an edge returns to it. */
    private fun springBack() {
        rest(zoom)
        val x = floor(maxX).toInt()
        val y = floor(maxY).toInt()
        if (scroller.springBack(panX.roundToInt(), panY.roundToInt(), -x, x, -y, y)) postInvalidateOnAnimation()
    }

    /** One step of the fling or of the return from past an edge, taken on every frame it draws. */
    private fun fling() {
        if (scroller.isFinished || !scroller.computeScrollOffset()) return
        panX = scroller.currX.toFloat()
        panY = scroller.currY.toFloat()
        postInvalidateOnAnimation()
    }

    private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            pinchX = d.focusX
            pinchY = d.focusY
            return true
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            // Two fingers moving together pan the image in the same gesture as the pinch
            val moveX = d.focusX - pinchX
            val moveY = d.focusY - pinchY
            pinchX = d.focusX
            pinchY = d.focusY
            if (bitmap == null || (glide != null && !pinchOpening) || dismissing) return true
            dragX = 0f
            // A pinch in the slot opens the image and zooms it on the way, so the first step already counts
            if (spread == 0f && glide == null) glideTo(1f, zoom, panX, panY, pinch = true)
            zoomTo(zoom * d.scaleFactor, d.focusX, d.focusY, moveX, moveY)
            return true
        }
    }).apply {
        // A tap and then a drag is the detector's one-finger zoom. Here it is a tap that opens the
        // image and a drag that closes it again
        isQuickScaleEnabled = false
    }

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            // In the slot a double tap means nothing, so the tap doesn't have to wait to see if it becomes one
            tap()
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            // Open, the first tap of a double tap would otherwise show or hide the video's controls on its way to the zoom
            if (raised && !openTap && !closing) onTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            // To the detector, a swipe that closely follows the tap that opened the image starts as a double tap
            if (bitmap == null || glide != null || spread < 1f || dismissing || openTap) return true
            if (isZoomed) {
                glideTo(1f, 1f, 0f, 0f)
            } else {
                val cx = e.x - frame.centerX()
                val cy = e.y - frame.centerY()
                val k = DOUBLE_TAP_ZOOM / zoom
                rest(DOUBLE_TAP_ZOOM)
                glideTo(1f, DOUBLE_TAP_ZOOM, (cx - (cx - panX) * k).coerceIn(-maxX, maxX), (cy - (cy - panY) * k).coerceIn(-maxY, maxY))
            }
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaleDetector.isInProgress || e2.pointerCount > 1) return true
            // Pages turn in the slot only, where an open image is closed before the next one is looked at.
            // In a gallery a move that starts out more sideways than up or down turns them open too
            if (raised) {
                if (!gallery || dismissing || isZoomed || glide != null) return true
                if (!paging) {
                    if (abs(e2.x - downX) <= abs(e2.y - downY)) return true
                    paging = true
                    canDismiss = false
                }
            }
            val to = dragX - dx
            // Resists when there is no page on that side
            val blocked = (to > 0f && !canPrev) || (to < 0f && !canNext)
            dragX -= if (blocked) dx * 0.3f else dx
            invalidate()
            return true
        }

        /**
         * Telegram stops a fling dead at an edge, and drops it altogether when the image is let go
         * even a pixel past one, which a flick along an edge nearly always is. Here each axis runs on
         * its own: one past its edge comes back while the other carries on, and one that reaches its
         * edge at speed runs a little past it and returns
         */
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (glide != null) return true
            if (isZoomed) {
                rest(zoom)
                val x = floor(maxX).toInt()
                val y = floor(maxY).toInt()
                scroller.fling(
                    panX.roundToInt(), panY.roundToInt(),
                    if (x == 0) 0 else vx.roundToInt(), if (y == 0) 0 else vy.roundToInt(),
                    -x, x, -y, y,
                    if (x == 0) 0 else bounce, if (y == 0) 0 else bounce,
                )
                postInvalidateOnAnimation()
            } else if ((!raised || paging) && abs(vx) > FLICK_DP * resources.displayMetrics.density && abs(vx) > abs(vy) * 1.5f) {
                flingDir = if (vx < 0) 1 else -1
            }
            return true
        }
    }).apply {
        // A finger that rests before it moves would count as a long press, and then the detector
        // reports neither the drag nor the fling that follow
        setIsLongpressEnabled(false)
    }

    private companion object {
        /** Time for a full page to slide in. Shorter slides scale down from it. */
        const val SETTLE_MS = 140f

        /** Telegram's time for a double tap zoom, used for opening and closing too. */
        const val GLIDE_MS = 250L
        const val DOUBLE_TAP_ZOOM = 3f
        const val MAX_ZOOM = 12f

        /** How far past an edge a fling may carry the image before it comes back. */
        const val BOUNCE_DP = 24f

        /** Telegram's distance before a move up or down takes hold of the image. */
        const val DISMISS_START_DP = 30f

        /**
         * The part of the view's height a drag has to cover to close the image. Telegram asks for a
         * sixth, which is a long way for a thumb, and a twelfth closed it by accident
         */
        const val DISMISS_PART = 1f / 8f

        /** The speed, in dp a second, from which a sideways move in the slot counts as a flick to the next page. */
        const val FLICK_DP = 600f

        /** The same for closing an open image, which a flick should not do by accident. */
        const val DISMISS_FLICK_DP = 1500f
    }

    private fun tap() {
        openTap = spread == 0f
        open()
    }

    // No click listener is set, so super plays no click sound. It only reports the click to accessibility
    override fun performClick(): Boolean {
        super.performClick()
        if (raised) onTap?.invoke() else tap()
        return true
    }

    /** Ticks once each time the drag crosses the distance that commits it, either way. Below API 34 there is no such tick */
    private fun feelCommit() {
        val moved = dragX - downDragX
        val past = when {
            dismissing -> abs(panY) > height * DISMISS_PART
            raised && !paging -> false
            else -> abs(moved) > frame.width() * 0.2f && (if (moved < 0) canNext else canPrev)
        }
        if (past == pastCommit) return
        pastCommit = past
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        performHapticFeedback(if (past) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            // In its slot the image has the header and the buttons lying over the rest of the view, and what they let through isn't for it
            if (!raised && !slot.contains(event.x, event.y)) return false
            flingDir = 0
            paging = false
            settle?.cancel()
            downDragX = dragX
            pastCommit = false
            downX = event.x
            downY = event.y
            // An image still on its way open can be dragged shut already, or the swipe that follows a tap closely is lost
            canDismiss = zoom == 1f && if (glide == null) spread == 1f else settling
            speed?.recycle()
            // The detector reports no fling for a drag that starts right after a tap, which it takes for a double tap
            speed = if (canDismiss) VelocityTracker.obtain() else null
        }
        speed?.addMovement(event)
        // A second finger means a pinch, and what is left of it afterwards isn't a drag from where the first one landed
        if (action == MotionEvent.ACTION_POINTER_DOWN && !dismissing) canDismiss = false
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) scroller.forceFinished(true)
        scaleDetector.onTouchEvent(event)
        gestures.onTouchEvent(event)
        if (action == MotionEvent.ACTION_DOWN) openTap = false

        val single = event.pointerCount == 1
        if (action == MotionEvent.ACTION_MOVE && single && tracking && isZoomed && glide == null) pan(lastX - event.x, lastY - event.y)
        if (action == MotionEvent.ACTION_MOVE && single && canDismiss && zoom == 1f && (glide == null || settling)) dismiss(event)
        if (action == MotionEvent.ACTION_MOVE) feelCommit()
        // The finger left over from a pinch starts from where it is now
        tracking = single
        lastX = event.x
        lastY = event.y

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            // Measured from where the finger landed, so catching a slide mid-way and letting go doesn't turn back
            val moved = dragX - downDragX
            if (dismissing) {
                val away = abs(panY) > height * DISMISS_PART || flickedAway()
                dismissing = false
                if (action == MotionEvent.ACTION_UP && away) {
                    performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                    close()
                } else {
                    glideTo(1f, 1f, 0f, 0f)
                }
            }
            speed?.recycle()
            speed = null
            var dir = when {
                (raised && !paging) || action == MotionEvent.ACTION_CANCEL -> 0
                // A flick back after peeking at the neighbour returns to the current photo
                flingDir != 0 -> if (moved * flingDir > 0f) 0 else flingDir
                abs(moved) > frame.width() * 0.2f -> if (moved < 0) 1 else -1
                else -> 0
            }
            if ((dir > 0 && !canNext) || (dir < 0 && !canPrev)) dir = 0
            if (dir != 0) {
                performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                turn(dir)
            }
            settle()
            // Unless the detector has just started a fling, which sees to the edges itself
            if (isZoomed && glide == null && scroller.isFinished) springBack()
            // The index changes right away and only the picture trails, so a folder tap mid-slide files the new photo
            if (dir != 0) onSwipe?.invoke(dir)
        }
        return true
    }
}
