package app.olauncher.widgets.hosted

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.StackView
import kotlin.math.abs

/**
 * Hosts one app widget. Scrollable collections inside the widget claim vertical drags from the
 * page and give them back for horizontal drags (pager) or when they cannot scroll further.
 */
class WidgetHostView(context: Context) : AppWidgetHostView(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var target: View? = null
    private var claiming = false
    private var downX = 0f
    private var downY = 0f
    private var lastReportedW = 0
    private var lastReportedH = 0

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            target = findCollection(this, ev.x, ev.y)
            claiming = target != null
            if (claiming) {
                downX = ev.x
                downY = ev.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
        }
        val handled = super.dispatchTouchEvent(ev)
        when (ev.actionMasked) {
            // After super, because AbsListView itself asks the parent not to intercept once it scrolls.
            MotionEvent.ACTION_MOVE -> if (claiming) checkClaim(ev)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                target = null
                claiming = false
            }
        }
        return handled
    }

    private fun checkClaim(ev: MotionEvent) {
        val dx = abs(ev.x - downX)
        val rawDy = ev.y - downY
        val dy = abs(rawDy)
        if (dx > slop && dx > 2 * dy) {
            release()
        } else if (dy > slop) {
            val list = target as? AbsListView
            // A finger moving down scrolls the list towards its top.
            val direction = if (rawDy > 0) -1 else 1
            if (list != null && !list.canScrollVertically(direction)) release() else claiming = false
        }
    }

    private fun release() {
        claiming = false
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun findCollection(group: ViewGroup, x: Float, y: Float): View? {
        for (i in group.childCount - 1 downTo 0) {
            val child = group.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            val cx = x + group.scrollX - child.left
            val cy = y + group.scrollY - child.top
            if (cx < 0 || cy < 0 || cx >= child.width || cy >= child.height) continue
            if (child is StackView) return child
            if (child is AbsListView && (child.canScrollVertically(1) || child.canScrollVertically(-1))) return child
            if (child is ViewGroup) findCollection(child, cx, cy)?.let { return it }
        }
        return null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != lastReportedW || h != lastReportedH)) {
            lastReportedW = w
            lastReportedH = h
            post { report(w, h) }
        }
    }

    private fun report(w: Int, h: Int) {
        val density = resources.displayMetrics.density
        val wDp = w / density
        val hDp = h / density
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(Bundle(), listOf(SizeF(wDp, hDp)))
        } else {
            @Suppress("DEPRECATION")
            updateAppWidgetSize(null, wDp.toInt(), hDp.toInt(), wDp.toInt(), hDp.toInt())
        }
    }
}
