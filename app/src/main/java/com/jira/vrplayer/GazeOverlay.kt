package com.jira.vrplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.*

class GazeOverlay(context: Context, private val pose: () -> Pose,
                  projection: Projection, private val eyeOffset: () -> Float,
                  private val command: (String) -> Unit,
                  private val browserClick: (Float, Float) -> Unit,
                  private val uv: (Pose) -> Pair<Float,Float>?) : View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val buttonBounds = RectF()
    private val labels=listOf("-10s", "Play/Pause", "+10s", "Recenter", "SBS Mode", "Exit VR", "Gaze click", "Zoom +", "Zoom -")
    private val menu=GazeMenuState(projection != Projection.FLAT)
    private var stableUv: Pair<Float,Float>?=null; private var stableSince=0L; private var clicked=false
    var gazeEnabled=false
    var videoRegionUnavailable = false
    private var message=if (projection == Projection.FLAT) "Tilt up/down to open controls" else "Tilt, return to center, and tilt again for controls"
    private var messageUntil=SystemClock.uptimeMillis()+5000
    fun reset() { menu.reset(SystemClock.uptimeMillis());clearBrowserDwell() }
    fun showMessage(s: String) { message=s; messageUntil=SystemClock.uptimeMillis()+2200 }
    private fun clearBrowserDwell() { stableUv=null;clicked=false;stableSince=0L }
    private fun update(p: Pose, now: Long) {
        val wasOpen=menu.anchor!=null
        val selected=menu.update(p,now)
        if(selected!=null){clearBrowserDwell();post { command(labels[selected]) };return}
        if(wasOpen || menu.anchor!=null){clearBrowserDwell();return}
        if(gazeEnabled && now>menu.cooldownUntilMs && abs(p.pitch)<18) {
            val next=uv(p)
            if(next==null){clearBrowserDwell();return}
            val old=stableUv
            if(old==null || hypot(next.first-old.first,next.second-old.second)>.035f) {
                stableUv=next;stableSince=now;clicked=false
            } else if(!clicked && now-stableSince>=1500) {clicked=true;post { browserClick(next.first,next.second) }}
        } else {
            clearBrowserDwell()
        }
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c);val now=SystemClock.uptimeMillis();val p=pose();update(p,now)
        val half=width/2f; val cy=height/2f; val scale=min(half,height.toFloat())/88f
        for(eye in 0..1) {
            val cx=(eye+.5f)*half + (if (eye == 0) 1f else -1f) * eyeOffset() * half / 2f
            c.save();c.clipRect(eye*half,0f,(eye+1)*half,height.toFloat())
            paint.style=Paint.Style.STROKE;paint.strokeWidth=2f;paint.color=Color.WHITE;c.drawCircle(cx,cy,7f,paint)
            val base=menu.anchor
            if(base!=null){
                val dx=GazeMenuState.angleDelta(p.yaw,base.yaw); val dy=p.pitch-base.pitch
                labels.forEachIndexed { i,s ->
                    val (tx,ty)=GazeMenuState.target(i);val x=cx+(tx-dx)*scale;val y=cy-(ty-dy)*scale
                    val w=GazeMenuState.BUTTON_HALF_WIDTH*scale; val h=GazeMenuState.BUTTON_HALF_HEIGHT*scale
                    val r=buttonBounds.apply { set(x-w,y-h,x+w,y+h) }
                    paint.style=Paint.Style.FILL;paint.color=if(i==menu.candidate && menu.selectionArmed)0xEF216C85.toInt() else 0xDD26313F.toInt();c.drawRoundRect(r,6f,6f,paint)
                    paint.color=Color.WHITE;paint.textAlign=Paint.Align.CENTER;paint.textSize=scale*2.3f;c.drawText(s,x,y+paint.textSize/3,paint)
                    if(i==menu.candidate && menu.selectionArmed){paint.color=0xFF8DE4FF.toInt();c.drawRect(r.left,r.bottom-3f,r.left+r.width()*menu.progress(now),r.bottom,paint)}
                }
            } else if(gazeEnabled && stableUv!=null && !clicked) {
                paint.color=0xFF8DE4FF.toInt();paint.style=Paint.Style.STROKE;c.drawArc(cx-12,cy-12,cx+12,cy+12,-90f,360f*((now-stableSince)/1500f).coerceIn(0f,1f),false,paint)
            }
            if(now<messageUntil){paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.textAlign=Paint.Align.CENTER;paint.textSize=scale*2.3f;c.drawText(message,cx,height-16f,paint)}
            if(videoRegionUnavailable){
                paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.textAlign=Paint.Align.CENTER;paint.textSize=scale*2.3f
                c.drawText("No visible HTML5 video. Try full-screen video or switch to Mono.",cx,height-50f,paint)
            }
            c.restore()
        }
        if(isAttachedToWindow)postInvalidateDelayed(33)
    }
}
