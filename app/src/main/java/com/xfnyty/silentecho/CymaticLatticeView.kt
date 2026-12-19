package com.xfnyty.silentecho
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class CymaticLatticeView @JvmOverloads constructor(
  context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
  private var azimuthDeg = 0f; private var resonanceFlux = 0.15f; private var pulseWave = 0f
  private var magUt = 45f; private var magDelta = 0f; private var anomalyDeg = 0f
  private var activeSensors = 0; private var totalSensors = 42
  private var triadTotal = 666; private var harmonicTotal = 888
  private var axiomPackets = 0L; private var axiomState = "HARMONIC_LOCK"
  private var orbitYaw = 35f; private var orbitPitch = 28f
  private var lastX = 0f; private var lastY = 0f; private var lastNodeMs = 0L

  private data class Node(val x:Float, val y:Float, val z:Float, val d:Float, val born:Long, val ttl:Long, val k:Int)
  private val nodes = ArrayList<Node>(160)

  private val bgP = Paint().apply { color = Color.parseColor("#060910") }
  private val gridP = Paint(1).apply { color = Color.parseColor("#1A2639"); strokeWidth = 1.5f; style = Paint.Style.STROKE }
  private val latP = Paint(1).apply { color = Color.parseColor("#253A56"); strokeWidth = 1.2f; style = Paint.Style.STROKE }
  private val magP = Paint(1).apply { color = Color.parseColor("#00E5FF"); strokeWidth = 2f; style = Paint.Style.STROKE }
  private val combP = Paint(1).apply { color = Color.parseColor("#FF41D2"); strokeWidth = 2.6f; style = Paint.Style.STROKE }
  private val edgeP = Paint(1).apply { color = Color.WHITE; strokeWidth = 1.2f; style = Paint.Style.STROKE }
  private val fogP = Paint(1).apply { style = Paint.Style.FILL }
  private val txtP = Paint(1).apply { color = Color.parseColor("#7DD3FC"); textSize = 24f; isFakeBoldText = true }
  private val axP = Paint(1).apply { color = Color.parseColor("#C084FC"); textSize = 21f; isFakeBoldText = true }

  fun configureCore(triad: Int, harmonic: Int) { triadTotal = triad; harmonicTotal = harmonic; invalidate() }

  fun updateRadar(
    azimuth: Float, flux: Float, pulse: Float, uT: Float, delta: Float,
    vectorDeg: Float, active: Int, total: Int, packets: Long, state: String
  ) {
    azimuthDeg = azimuth; resonanceFlux = flux.coerceIn(0.05f, 1f); pulseWave = pulse.coerceIn(0f, 1f)
    magUt = uT; magDelta = delta; anomalyDeg = vectorDeg
    activeSensors = active; totalSensors = if (total > 0) total else 42
    axiomPackets = packets; axiomState = state
    val now = System.currentTimeMillis()
    if (now - lastNodeMs >= 128L) {
      val m = abs(delta) >= 4f; val f = flux >= 0.45f
      if (m || f || nodes.size < 18) {
        val az = Math.toRadians(vectorDeg.toDouble())
        val el = Math.toRadians(((pulse - 0.5f) * 90f).toDouble())
        val r = 0.35f + (delta / 65f).coerceIn(0f, 0.55f)
        val k = if (m && f) 2 else if (m) 1 else 0
        val ttl = if (k == 1) 14000L else if (k == 2) 12000L else 3800L
        nodes.add(Node((r*cos(el)*cos(az)).toFloat(), (r*sin(el)).toFloat(), (r*cos(el)*sin(az)).toFloat(), delta, now, ttl, k))
        if (nodes.size > 160) nodes.removeAt(0)
        lastNodeMs = now
      }
    }
    invalidate()
  }

  override fun onTouchEvent(e: MotionEvent): Boolean {
    if (e.actionMasked == 0) { lastX = e.x; lastY = e.y; return true }
    if (e.actionMasked == 2) {
      orbitYaw = (orbitYaw + (e.x - lastX) * 0.35f) % 360f
      orbitPitch = (orbitPitch + (e.y - lastY) * 0.25f).coerceIn(-75f, 75f)
      lastX = e.x; lastY = e.y; invalidate(); return true
    }
    return super.onTouchEvent(e)
  }

  private fun proj(x:Float, y:Float, z:Float, cx:Float, cy:Float, s:Float): FloatArray {
    val yr = Math.toRadians(orbitYaw.toDouble()); val pr = Math.toRadians(orbitPitch.toDouble())
    val x1 = x*cos(yr) - z*sin(yr); val z1 = x*sin(yr) + z*cos(yr)
    val y2 = y*cos(pr) - z1*sin(pr); val z2 = y*sin(pr) + z1*cos(pr)
    val k = 2.4f / (2.4f + z2.toFloat()).coerceAtLeast(0.5f)
    return floatArrayOf(cx + x1.toFloat()*s*k, cy - y2.toFloat()*s*k, k)
  }

  override fun onDraw(c: Canvas) {
    super.onDraw(c)
    val w = width.toFloat(); val h = height.toFloat(); if (w <= 0f || h <= 0f) return
    c.drawRect(0f, 0f, w, h, bgP)
    val cx = w*0.5f; val cy = h*0.5f; val s = min(w, h)*0.42f; val now = System.currentTimeMillis()
    for (i in -6..6) {
      val g = i / 6f
      val a = proj(g,-0.55f,-1f,cx,cy,s); val b = proj(g,-0.55f,1f,cx,cy,s)
      c.drawLine(a[0],a[1],b[0],b[1],gridP)
      val d = proj(-1f,-0.55f,g,cx,cy,s); val e = proj(1f,-0.55f,g,cx,cy,s)
      c.drawLine(d[0],d[1],e[0],e[1],gridP)
    }
    for (ring in -2..2) {
      val el = Math.toRadians(ring * 26.0); val y = sin(el).toFloat()*0.78f; val rr = cos(el).toFloat()*0.78f
      var prev: FloatArray? = null
      for (deg in 0..360 step 20) {
        val r = Math.toRadians(deg.toDouble())
        val pt = proj((rr*cos(r)).toFloat(), y, (rr*sin(r)).toFloat(), cx, cy, s)
        if (prev != null) c.drawLine(prev[0],prev[1],pt[0],pt[1],latP)
        prev = pt
      }
    }
    nodes.removeAll { now - it.born > it.ttl }
    for (n in nodes) if (n.k == 0) {
      val life = (1f - (now - n.born).toFloat()/n.ttl).coerceIn(0f,1f)
      val pt = proj(n.x,n.y,n.z,cx,cy,s); val rad = (34f*pt[2]).coerceAtLeast(14f)
      fogP.shader = RadialGradient(pt[0],pt[1],rad, Color.argb((life*115).toInt(),255,82,42), Color.argb(0,220,130,35), Shader.TileMode.CLAMP)
      c.drawCircle(pt[0],pt[1],rad,fogP)
    }
    fogP.shader = null
    for (n in nodes) if (n.k != 0) {
      val life = (1f - (now - n.born).toFloat()/n.ttl).coerceIn(0f,1f)
      val pt = proj(n.x,n.y,n.z,cx,cy,s); val br = (14f*pt[2] + abs(n.d)*0.25f).coerceIn(8f,38f)
      if (n.k == 2) {
        combP.alpha = (life*255).toInt().coerceIn(20,255); edgeP.alpha = (life*220).toInt().coerceIn(20,255)
        c.drawCircle(pt[0],pt[1],br,combP); c.drawCircle(pt[0],pt[1],br*0.52f,edgeP)
      } else {
        magP.alpha = (life*240).toInt().coerceIn(20,255)
        c.drawCircle(pt[0],pt[1],br,magP); c.drawCircle(pt[0],pt[1],br*0.58f,magP)
      }
    }
    c.drawText("SILENT ECHO // 3D+ FIELD TENSOR (ORBIT)", 24f, 40f, txtP)
    c.drawText("AXIOM 7.83 Hz | PKT #$axiomPackets [$axiomState]", 24f, 70f, axP)
    c.drawText("MAG: ${magUt.roundToInt()} μT (Δ${magDelta.roundToInt()}) | NODES: ${nodes.size} | SENSORS: $activeSensors/$totalSensors", 24f, h-24f, txtP)
  }
}
