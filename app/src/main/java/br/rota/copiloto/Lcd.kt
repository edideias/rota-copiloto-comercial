package br.rota.copiloto

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Números de LCD de 7 segmentos (roxo neon). Desenha os dígitos sozinho, sem depender de fonte. */
class LcdView(ctx: Context, private val escala: Float) : View(ctx) {
    var texto: String = "--,-"
        set(v) { field = v; requestLayout(); invalidate() }
    var corAcesa: Int = Color.parseColor("#C15CFF")
        set(v) { field = v; invalidate() }
    var corApagada: Int = Color.parseColor("#2B1747")
        set(v) { field = v; invalidate() }

    private val altura = 56f * escala
    private val espessura = 6f * escala
    private val espaco = 12f * escala
    private val larguraDigito = altura * 0.56f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // segmentos acesos por caractere: a=topo, b=alto-direita, c=baixo-direita, d=base, e=baixo-esquerda, f=alto-esquerda, g=meio
    private val mapa = mapOf(
        '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc",
        '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g"
    )

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    private fun larguraDe(c: Char) = if (c == ',' || c == '.') espessura * 2.4f + espaco else larguraDigito + espaco

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val total = texto.sumOf { larguraDe(it).toDouble() }.toFloat() + espessura
        setMeasuredDimension(total.toInt(), altura.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        var x = 0f
        val t = espessura
        val h = altura
        val m = h / 2f
        for (c in texto) {
            if (c == ',' || c == '.') {
                val r = t * 0.55f
                paint.color = corAcesa
                paint.setShadowLayer(10f * escala, 0f, 0f, corAcesa)
                canvas.drawCircle(x + r, h - r, r, paint)
                x += larguraDe(c)
                continue
            }
            val w = larguraDigito
            val acesos = mapa[c] ?: ""
            for (seg in "abcdefg") {
                val on = acesos.contains(seg)
                paint.color = if (on) corAcesa else corApagada
                paint.setShadowLayer(if (on) 10f * escala else 0f, 0f, 0f, corAcesa)
                canvas.drawPath(segmento(seg, x, w, t, h, m), paint)
            }
            x += larguraDe(c)
        }
    }

    /** Um segmento com as pontas em bisel, como nos LCDs de relógio. */
    private fun segmento(seg: Char, x: Float, w: Float, t: Float, h: Float, m: Float): Path {
        val p = Path()
        val g = t * 0.15f
        if (seg == 'a' || seg == 'g' || seg == 'd') {
            val yc = when (seg) { 'a' -> t / 2f; 'g' -> m; else -> h - t / 2f }
            val x1 = x + t / 2f + g; val x2 = x + w - t / 2f - g
            p.moveTo(x1, yc); p.lineTo(x1 + t / 2f, yc - t / 2f); p.lineTo(x2 - t / 2f, yc - t / 2f)
            p.lineTo(x2, yc); p.lineTo(x2 - t / 2f, yc + t / 2f); p.lineTo(x1 + t / 2f, yc + t / 2f)
        } else {
            val xc = when (seg) { 'f', 'e' -> x + t / 2f; else -> x + w - t / 2f }
            val y1: Float; val y2: Float
            when (seg) {
                'f', 'b' -> { y1 = t / 2f + g; y2 = m - g }
                else -> { y1 = m + g; y2 = h - t / 2f - g }
            }
            p.moveTo(xc, y1); p.lineTo(xc + t / 2f, y1 + t / 2f); p.lineTo(xc + t / 2f, y2 - t / 2f)
            p.lineTo(xc, y2); p.lineTo(xc - t / 2f, y2 - t / 2f); p.lineTo(xc - t / 2f, y1 + t / 2f)
        }
        p.close()
        return p
    }
}
