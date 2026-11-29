package cloud.samlo.couch.mosaic

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.LinearInterpolator
import cloud.samlo.couch.ui.Tokens

/**
 * The cold-start entrance: each view fades in and rises into place after its own delay, all driven
 * by one animator that sets alpha and translationY (render properties, no layout, nothing allocated
 * per frame), every step eased with [Tokens.ease]. [finish] jumps to the end, so a key press never
 * waits for it.
 */
class MosaicIntro {
    private class Step(val view: View, val delayMs: Long, val durationMs: Long, val risePx: Float)

    private val steps = ArrayList<Step>()
    private var animator: ValueAnimator? = null

    fun add(view: View, delayMs: Long, durationMs: Long, risePx: Float) {
        steps += Step(view, delayMs, durationMs, risePx)
    }

    /** Starts from every view hidden and low; with animations off, nothing moves. */
    fun start() {
        if (steps.isEmpty()) return
        if (!ValueAnimator.areAnimatorsEnabled()) {
            steps.clear()
            return
        }
        steps.forEach {
            it.view.alpha = 0f
            it.view.translationY = it.risePx
        }
        val total = steps.maxOf { it.delayMs + it.durationMs }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = total
            interpolator = LinearInterpolator()
            addUpdateListener {
                val elapsed = it.animatedFraction * total
                for (step in steps) {
                    val t = ((elapsed - step.delayMs) / step.durationMs).coerceIn(0f, 1f)
                    val e = Tokens.ease.getInterpolation(t)
                    step.view.alpha = e
                    step.view.translationY = step.risePx * (1f - e)
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = settle()
            })
            start()
        }
    }

    /** Jumps to the end state if running. */
    fun finish() {
        animator?.let { if (it.isRunning) it.end() }
    }

    private fun settle() {
        steps.forEach {
            it.view.alpha = 1f
            it.view.translationY = 0f
        }
        steps.clear()
        animator = null
    }
}
