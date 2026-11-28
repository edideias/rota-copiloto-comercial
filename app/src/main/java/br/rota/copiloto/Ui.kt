package br.rota.copiloto

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Paleta branco + roxo. Verde/amarelo/vermelho ficam só para o semáforo. */
object C {
    /** Escala dos cantos arredondados (0 = reto). Muda com o modelo escolhido. */
    var RS = 1f
    var PURPLE = Color.parseColor("#6D28D9")
    var PURPLE_DARK = Color.parseColor("#4C1D95")
    var PURPLE_LIGHT = Color.parseColor("#EDE9FE")
    var BG = Color.parseColor("#F6F4FB")
    var WHITE = Color.WHITE
    var TEXT = Color.parseColor("#1E1B3A")
    var MUTED = Color.parseColor("#6B7280")
    var LINE = Color.parseColor("#E5E1F0")
    /** Verde/amarelo/vermelho do semáforo. O editor visual pode trocar. */
    var GOOD = Color.parseColor("#16A34A")
    var MID = Color.parseColor("#FFE500") // amarelo puro (não âmbar)
    var BAD = Color.parseColor("#DC2626")
    /** Escala do texto do app inteiro (1 = 100%). O editor visual pode trocar. */
    var TXT = 1f
}

object Fonts {
    private val cache = HashMap<Int, Typeface>()
    private var family = 0

    /** Família de fonte do modelo: 0 Poppins, 1 serifada, 2 monoespaçada, 3 preta (pesada), 4 condensada. */
    fun setFamily(f: Int) {
        if (f != family) {
            family = f
            cache.clear()
        }
    }

    /** 0 regular, 1 medium, 2 semibold, 3 bold. */
    fun get(ctx: Context, weight: Int): Typeface = cache.getOrPut(weight) {
        val bold = weight >= 2
        when (family) {
            1 -> Typeface.create("serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            2 -> Typeface.create("monospace", if (bold) Typeface.BOLD else Typeface.NORMAL)
            3 -> if (bold) Typeface.create("sans-serif-black", Typeface.NORMAL) else Typeface.create("sans-serif-medium", Typeface.NORMAL)
            4 -> Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
            else -> try {
                ctx.resources.getFont(
                    when (weight) {
                        0 -> R.font.poppins_regular
                        1 -> R.font.poppins_medium
                        2 -> R.font.poppins_semibold
                        else -> R.font.poppins_bold
                    }
                )
            } catch (e: Exception) {
                Typeface.DEFAULT
            }
        }
    }
}

class Ui(val ctx: Context) {
    private val density = ctx.resources.displayMetrics.density

    fun dp(v: Int): Int = (v * density).toInt()
    fun dpf(v: Float): Float = v * density
    fun font(w: Int): Typeface = Fonts.get(ctx, w)

    fun tv(s: CharSequence, sp: Float = 14f, color: Int = C.TEXT, w: Int = 0, center: Boolean = false): TextView =
        TextView(ctx).apply {
            // rótulo fixo: mostra o texto que o usuário escolheu (se trocou) e, no modo editar, vira alvo de toque
            val chave = (s as? String)?.takeIf { Textos.editavel(it) }
            text = if (chave != null) Textos.de(chave) else s
            textSize = sp * C.TXT
            setTextColor(color)
            typeface = font(w)
            if (center) gravity = Gravity.CENTER
            if (Textos.editando && chave != null) {
                paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
                setOnClickListener { Textos.onEditar?.invoke(chave, Textos.de(chave)) }
            }
        }

    fun round(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dpf(radius.toFloat() * C.RS)
            if (stroke > 0) setStroke(dp(stroke), strokeColor)
        }

    fun vbox(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun hbox(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun card(): LinearLayout = vbox().apply {
        background = round(C.WHITE, 20)
        elevation = dpf(2f)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, top: Int = 0, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).also { it.topMargin = dp(top) }

    fun space(h: Int): View = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

    fun button(label: String, filled: Boolean = true, onClick: () -> Unit): TextView =
        tv(label, 15f, if (filled) C.WHITE else C.PURPLE, 2, true).apply {
            background = round(if (filled) C.PURPLE else C.PURPLE_LIGHT, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
            // no modo editar o toque continua sendo a ação do botão; toque longo troca o nome dele
            if (Textos.editando && Textos.editavel(label)) {
                setOnLongClickListener { Textos.onEditar?.invoke(label, Textos.de(label)); true }
            }
            layoutParams = lp(top = 10)
        }

    fun toggle(checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(ctx).apply {
        isChecked = checked
        val on = intArrayOf(android.R.attr.state_checked)
        val off = intArrayOf()
        thumbTintList = ColorStateList(arrayOf(on, off), intArrayOf(C.WHITE, C.WHITE))
        trackTintList = ColorStateList(arrayOf(on, off), intArrayOf(C.PURPLE, Color.parseColor("#D1D5DB")))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    fun checkbox(checked: Boolean, enabled: Boolean = true): TextView =
        tv(if (checked) "✓" else "", 16f, C.WHITE, 3, true).apply {
            background = if (checked) round(C.PURPLE, 8) else round(C.WHITE, 8, 2, Color.parseColor("#C9C4D8"))
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            alpha = if (enabled) 1f else 0.5f
        }

    fun segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit): LinearLayout =
        hbox().apply {
            background = round(C.PURPLE_LIGHT, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            options.forEachIndexed { i, label ->
                val on = i == selected
                addView(
                    tv(label, 13f, if (on) C.WHITE else C.PURPLE, if (on) 2 else 1, true).apply {
                        background = if (on) round(C.PURPLE, 11) else null
                        setPadding(dp(8), dp(10), dp(8), dp(10))
                        setOnClickListener { onSelect(i) }
                    },
                    lp(0, weight = 1f)
                )
            }
        }

    fun circleNumber(n: Int): TextView =
        tv(n.toString(), 14f, C.PURPLE, 2, true).apply {
            background = round(C.PURPLE_LIGHT, 16)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        }

    /** Lista numerada de passos. */
    fun numbered(items: List<String>): LinearLayout = vbox().apply {
        items.forEachIndexed { i, s ->
            val row = hbox()
            row.addView(circleNumber(i + 1))
            row.addView(tv(s, 14f, C.TEXT, 0).apply { setPadding(dp(12), 0, 0, 0) }, lp(0, weight = 1f))
            addView(row, lp(top = 12))
        }
    }

    fun statusPill(text: String, ok: Boolean): TextView =
        tv((if (ok) "✓  " else "!  ") + text, 14f, if (ok) C.GOOD else Color.parseColor("#B45309"), 2, true).apply {
            background = round(if (ok) Color.parseColor("#E8F7EE") else Color.parseColor("#FEF3C7"), 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = lp(top = 16)
        }
}

/**
 * Barra de faixa com duas alças: abaixo da primeira = vermelho (ruim),
 * entre as duas = amarelo (média), acima da segunda = verde (bom).
 */
class RangeBar(
    ctx: Context,
    private val min: Double,
    private val max: Double,
    private val step: Double,
    private var low: Double,
    private var high: Double,
    private val fmt: (Double) -> String,
    private val onDone: (Double, Double) -> Unit
) : View(ctx) {

    private val ui = Ui(ctx)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ui.font(2)
        textSize = ui.dpf(15f)
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private var active = 0 // 1 = ruim, 2 = bom

    private val padX get() = ui.dpf(26f)
    private val trackY get() = height / 2f
    private fun xOf(v: Double): Float = padX + ((v.coerceIn(min, max) - min) / (max - min)).toFloat() * (width - 2 * padX)
    private fun vOf(x: Float): Double {
        val f = ((x - padX) / (width - 2 * padX)).coerceIn(0f, 1f)
        val raw = min + f * (max - min)
        return Math.round(raw / step) * step
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), ui.dp(130))
    }

    override fun onDraw(c: Canvas) {
        val th = ui.dpf(9f)
        val xl = xOf(low)
        val xh = xOf(high)
        val left = padX
        val right = width - padX
        paint.style = Paint.Style.FILL
        val r = th / 2
        paint.color = C.BAD
        c.drawRoundRect(RectF(left, trackY - th / 2, xl + r, trackY + th / 2), r, r, paint)
        paint.color = C.MID
        c.drawRect(xl, trackY - th / 2, xh, trackY + th / 2, paint)
        paint.color = C.GOOD
        c.drawRoundRect(RectF(xh - r, trackY - th / 2, right, trackY + th / 2), r, r, paint)
        thumb(c, xl, C.BAD)
        thumb(c, xh, C.GOOD)
        pill(c, xh, trackY - ui.dpf(48f), fmt(high), C.GOOD, true)
        pill(c, xl, trackY + ui.dpf(48f), fmt(low), C.BAD, false)
    }

    private fun thumb(c: Canvas, x: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawCircle(x, trackY, ui.dpf(13f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = ui.dpf(4f)
        paint.color = color
        c.drawCircle(x, trackY, ui.dpf(11f), paint)
        paint.style = Paint.Style.FILL
    }

    private fun pill(c: Canvas, cx: Float, cy: Float, text: String, color: Int, above: Boolean) {
        val w = textPaint.measureText(text) + ui.dpf(28f)
        val h = ui.dpf(36f)
        val x = cx.coerceIn(w / 2, width - w / 2)
        paint.color = color
        paint.style = Paint.Style.FILL
        c.drawRoundRect(RectF(x - w / 2, cy - h / 2, x + w / 2, cy + h / 2), ui.dpf(10f), ui.dpf(10f), paint)
        val ty = if (above) cy + h / 2 else cy - h / 2
        val path = android.graphics.Path()
        val tipY = if (above) ty + ui.dpf(8f) else ty - ui.dpf(8f)
        path.moveTo(cx - ui.dpf(7f), ty)
        path.lineTo(cx + ui.dpf(7f), ty)
        path.lineTo(cx, tipY)
        path.close()
        c.drawPath(path, paint)
        val fm = textPaint.fontMetrics
        c.drawText(text, x, cy - (fm.ascent + fm.descent) / 2, textPaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                active = if (Math.abs(e.x - xOf(low)) <= Math.abs(e.x - xOf(high))) 1 else 2
                move(e.x)
            }
            MotionEvent.ACTION_MOVE -> move(e.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                onDone(low, high)
                active = 0
            }
        }
        return true
    }

    private fun move(x: Float) {
        val v = vOf(x)
        if (active == 1) low = v.coerceAtMost(high - step) else if (active == 2) high = v.coerceAtLeast(low + step)
        invalidate()
    }
}

/** Cartão que aparece por cima do Uber/99 (e na prévia das configurações). */
object OverlayCard {
    /** Só a prévia do editor usa: peças que devem aparecer mesmo sem acontecer (top, faixa, aviso). */
    var forcar: Set<String> = emptySet()
    /** Só a prévia do editor usa: a peça escolhida, com contorno amarelo. */
    var destaque: String? = null
    private var corAviso = Color.parseColor("#B91C1C")
    private var corAvisoTxt = Color.WHITE

    /** Quadro completo; com parada, ganha a moldura piscante em volta de tudo. */
    /** Modelo do ícone de piso escolhido em Configurar (0 a 5). */
    private var estiloIcone = 0

    fun build(ctx: Context, a: Analysis, p: Prefs): View {
        estiloIcone = p.cpI("estiloIcone", 0)
        val info = Destino.analisar(a.offer.destText, p, a.offer.pickupText)
        val motel = if (p.motelOn) info.motel else null
        val longa = Longa.motivo(a, info.distCentro, p)
        val v0 = montarComParada(ctx, a, p)
        val v1 = if (longa != null) avisoLonga(ctx, v0, longa, p) else v0
        val v2 = if (a.offer.platform == "inDriver" && p.contadorOn) contadorInDrive(ctx, v1, a, p) else v1
        return if (motel != null) avisoMotel(ctx, v2, motel, p) else v2
    }

    /** inDRIVE: contador de LCD roxo com a distância até o embarque, em cima do semáforo. Busca a sua posição agora. */
    private fun contadorInDrive(ctx: Context, conteudo: View, a: Analysis, p: Prefs): View {
        val ui = Ui(ctx)
        val size = p.cardFont.toFloat()
        val f = p.contadorTam / 100f
        val roxo = p.contadorCor
        val cinza = Color.rgb(196, 181, 253)
        val ponto = Destino.analisar(a.offer.pickupText, p).bairro?.let { Destino.localDoBairro(it) }
        val fundo = GradientDrawable().apply {
            setColor(Color.parseColor("#0D0716"))
            cornerRadius = ui.dpf(18f)
            setStroke(ui.dp(2), Color.parseColor("#A855F7"))
        }
        val caixa = ui.vbox().apply { background = fundo; gravity = Gravity.CENTER_HORIZONTAL; setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(10)) }
        caixa.addView(ui.tv("ATÉ O EMBARQUE", size * 0.62f, cinza, 0, true).apply { letterSpacing = 0.15f })
        val lcd = LcdView(ctx, ui.dpf(1f * f)).apply { corAcesa = roxo; texto = "--,-" }
        val linha = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, ui.dp(4), 0, ui.dp(4)) }
        linha.addView(lcd, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        linha.addView(ui.tv("km", size * 1.1f, roxo, 0, false).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(ui.dp(8), 0, 0, ui.dp(6))
        })
        if (p.contadorValorOn) {
            // valor oferecido ao lado do km, na mesma linha: legível de relance sem a caixa ficar alta
            val ganho = ui.vbox().apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(ui.dp(12), 0, 0, 0) }
            ganho.addView(ui.tv("GANHO", size * 0.5f, cinza, 0, true).apply { letterSpacing = 0.15f })
            ganho.addView(ui.tv(String.format(java.util.Locale("pt", "BR"), "R$ %.2f", a.offer.value), size * 1.6f * f, Color.WHITE, 0, true).apply {
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setShadowLayer(ui.dpf(4f), 0f, 0f, roxo)
            })
            linha.addView(ganho)
        }
        caixa.addView(linha)
        val legenda = ui.tv(if (ponto == null) "bairro do embarque não identificado" else "buscando sua posição…", size * 0.55f, cinza, 0, true)
        caixa.addView(legenda)
        if (ponto != null) {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            fun mostra(loc: android.location.Location) {
                val km = Destino.kmEntre(loc.latitude, loc.longitude, ponto.lat, ponto.lon)
                lcd.texto = String.format(java.util.Locale("pt", "BR"), "%.1f", km)
                legenda.text = "precisão ±${loc.accuracy.toInt()} m · centro do bairro"
            }
            // primeiro a posição já conhecida (aparece na hora), depois uma posição nova do GPS
            val conhecida = try {
                lm.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            } catch (_: SecurityException) { null }
            if (conhecida != null) mostra(conhecida)
            val ouvinte = object : android.location.LocationListener {
                override fun onLocationChanged(loc: android.location.Location) { mostra(loc) }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            }
            try {
                val prov = listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)
                    .firstOrNull { lm.isProviderEnabled(it) }
                if (prov == null) legenda.text = "ligue a localização do celular"
                else {
                    lm.requestSingleUpdate(prov, ouvinte, android.os.Looper.getMainLooper())
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try { lm.removeUpdates(ouvinte) } catch (_: Exception) {}
                    }, 15_000L)
                }
            } catch (_: SecurityException) {
                legenda.text = "libere a localização precisa do app (Ajuda)"
            }
        }
        val col = ui.vbox().apply { gravity = Gravity.CENTER_HORIZONTAL }
        col.addView(caixa, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(conteudo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = ui.dp(6); it.gravity = Gravity.CENTER_HORIZONTAL })
        return col
    }

    /** Corrida longa ou bairro longe do centro: faixa laranja piscando com o motivo (sem nome interno na tela). */
    private fun avisoLonga(ctx: Context, conteudo: View, motivo: String, p: Prefs): View {
        val ui = Ui(ctx)
        val cor = p.longaCor
        val size = p.cardFont.toFloat()
        val esp = ui.dp(6)
        val bg = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = ui.dpf(30f); setStroke(esp, cor) }
        val col = ui.vbox().apply { background = bg; setPadding(esp + ui.dp(3), esp + ui.dp(3), esp + ui.dp(3), esp + ui.dp(3)) }
        val fbg = GradientDrawable().apply { setColor(cor); cornerRadius = ui.dpf(20f) }
        val faixa = ui.vbox().apply { background = fbg; gravity = Gravity.CENTER; setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(8)) }
        val t1 = ui.tv("CORRIDA LONGA", size * 1.2f, Color.WHITE, 3, true).apply { maxLines = 1; includeFontPadding = false; gravity = Gravity.CENTER }
        val t2 = ui.tv(motivo, size * 0.85f, Color.WHITE, 3, true).apply { maxLines = 1; includeFontPadding = false; gravity = Gravity.CENTER }
        faixa.addView(t1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        faixa.addView(t2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(faixa, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(conteudo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = ui.dp(6); it.gravity = Gravity.CENTER_HORIZONTAL })
        val escuro = Color.rgb(Color.red(cor) / 3, Color.green(cor) / 3, Color.blue(cor) / 3)
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = p.longaMs.toLong(); repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener {
                val f = it.animatedValue as Float
                bg.setStroke(esp, Color.argb((60 + 195 * f).toInt(), Color.red(cor), Color.green(cor), Color.blue(cor)))
                fbg.setColor(Color.rgb((Color.red(escuro) + (Color.red(cor) - Color.red(escuro)) * f).toInt(),
                    (Color.green(escuro) + (Color.green(cor) - Color.green(escuro)) * f).toInt(),
                    (Color.blue(escuro) + (Color.blue(cor) - Color.blue(escuro)) * f).toInt()))
                t1.alpha = 0.55f + 0.45f * f
            }
        }
        col.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(x: View) { if (!anim.isStarted) anim.start() }
            override fun onViewDetachedFromWindow(x: View) { anim.cancel() }
        })
        anim.start()
        return col
    }

    /** Destino em motel: moldura grossa e faixa grande piscando em rosa neon. */
    private fun avisoMotel(ctx: Context, conteudo: View, nome: String, p: Prefs): View {
        val ui = Ui(ctx)
        val cor = p.motelCor
        val esc = p.motelTam / 100f
        val size = p.cardFont.toFloat()
        val esp = ui.dp(p.motelMoldura)
        val bg = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = ui.dpf(30f); setStroke(esp, cor) }
        val col = ui.vbox().apply { background = bg; setPadding(esp + ui.dp(3), esp + ui.dp(3), esp + ui.dp(3), esp + ui.dp(3)) }
        val fbg = GradientDrawable().apply { setColor(cor); cornerRadius = ui.dpf(20f) }
        val faixa = ui.vbox().apply { background = fbg; gravity = Gravity.CENTER; setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(8)) }
        val t1 = ui.tv(p.motelTexto, size * 2.6f * esc, Color.WHITE, 3, true).apply { maxLines = 1; includeFontPadding = false; gravity = Gravity.CENTER }
        faixa.addView(t1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(faixa, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(conteudo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = ui.dp(6); it.gravity = Gravity.CENTER_HORIZONTAL })
        val escuro = Color.rgb(Color.red(cor) / 3, Color.green(cor) / 3, Color.blue(cor) / 3)
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = p.motelMs.toLong(); repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener {
                val f = it.animatedValue as Float
                bg.setStroke(esp, Color.argb((60 + 195 * f).toInt(), Color.red(cor), Color.green(cor), Color.blue(cor)))
                fbg.setColor(Color.rgb((Color.red(escuro) + (Color.red(cor) - Color.red(escuro)) * f).toInt(),
                    (Color.green(escuro) + (Color.green(cor) - Color.green(escuro)) * f).toInt(),
                    (Color.blue(escuro) + (Color.blue(cor) - Color.blue(escuro)) * f).toInt()))
                t1.alpha = 0.55f + 0.45f * f
            }
        }
        col.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(x: View) { if (!anim.isStarted) anim.start() }
            override fun onViewDetachedFromWindow(x: View) { anim.cancel() }
        })
        anim.start()
        return col
    }

    private fun montarComParada(ctx: Context, a: Analysis, p: Prefs): View {
        val v = montar(ctx, a, p)
        if (a.offer.stops <= 0 || !p.paradaOn) return v
        val ui = Ui(ctx)
        val esp = ui.dp(Pecas.num(p, "paradaEsp"))
        val cor = Pecas.cor(p, "cor_parada_moldura") ?: p.paradaCorInt
        val bg = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = ui.dpf(30f); setStroke(esp, cor) }
        val fr = marcar(android.widget.FrameLayout(ctx).apply { background = bg; setPadding(esp + ui.dp(2), esp + ui.dp(2), esp + ui.dp(2), esp + ui.dp(2)) }, "moldaParada")
        fr.addView(v)
        val anim = android.animation.ValueAnimator.ofFloat(1f, 0.15f).apply {
            duration = p.paradaMs.toLong()
            repeatMode = android.animation.ValueAnimator.REVERSE
            repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener { bg.setStroke(esp, Color.argb((255 * (it.animatedValue as Float)).toInt(), Color.red(cor), Color.green(cor), Color.blue(cor))) }
        }
        fr.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(x: View) { if (!anim.isStarted) anim.start() }
            override fun onViewDetachedFromWindow(x: View) { anim.cancel() }
        })
        anim.start()
        return fr
    }

    val TAG_CORES = intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#111418"), Color.WHITE, Color.parseColor("#2563EB"))
    val TAG_NOMES = listOf("Roxo", "Preto", "Branco", "Azul")
    val PARADA_CORES = intArrayOf(Color.parseColor("#FF1F1F"), Color.parseColor("#FF7A00"), Color.parseColor("#FF2D95"), Color.parseColor("#FFD400"))
    val PARADA_NOMES = listOf("Vermelho", "Laranja", "Rosa", "Amarelo")

    /** Marca a view como peça do semáforo (o toque na prévia acha pelo nome) e realça a peça escolhida no editor. */
    private fun <T : View> marcar(v: T, id: String): T {
        v.tag = "peca:$id"
        if (destaque == id) {
            val d = v.resources.displayMetrics.density
            v.foreground = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke((2 * d).toInt().coerceAtLeast(2), Color.parseColor("#FACC15"))
                cornerRadius = 10 * d
            }
        }
        return v
    }

    /**
     * Semáforo compacto: um quadro só. Cada peça tem interruptor, tamanho e cor próprios (ver Pecas),
     * e o editor mostra as mesmas peças ao vivo na prévia.
     */
    private fun montarCompacto(ctx: Context, a: Analysis, p: Prefs): View {
        val ui = Ui(ctx)
        val verdict = when (a.verdict) { Verdict.GREEN -> C.GOOD; Verdict.YELLOW -> C.MID; Verdict.RED -> C.BAD }
        val top = forcar.contains("top") || p.isTop(a)
        val neon = p.topCorInt
        val ink = Color.parseColor("#06210A")
        val size = p.cardFont.toFloat() * p.cpI("escala", 100) / 100f
        val br = java.util.Locale("pt", "BR")
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        fun esc(k: String) = Pecas.num(p, k) / 100f
        val gap = Pecas.num(p, "espaco")
        val pad = Pecas.num(p, "respiro")
        val moldura = Pecas.num(p, "moldura")
        // a moldura é do semáforo; com SUPER ela pisca em neon, e a cor escolhida vale nas outras corridas
        val borda = if (top) neon else (Pecas.cor(p, "cor_moldura") ?: verdict)

        val frameBg = GradientDrawable().apply {
            setColor(Pecas.cor(p, "fundo") ?: Color.parseColor("#17142A"))
            cornerRadius = ui.dpf(Pecas.num(p, "raio").toFloat())
            setStroke(ui.dp(moldura), borda)
        }
        // largura escolhida (% da tela); se o conteúdo for maior, o quadro encolhe inteiro em vez de cortar
        val frame = marcar(ui.hbox().apply {
            background = frameBg; setPadding(ui.dp(pad), ui.dp(maxOf(4, pad - 2)), ui.dp(pad), ui.dp(maxOf(4, pad - 2)))
            if (p.cpB("largTotal", true)) minimumWidth = (ctx.resources.displayMetrics.widthPixels * p.cpI("larguraPct", 100) / 100) - ui.dp(Pecas.num(p, "margem") * 2)
            minimumHeight = ui.dp(p.cpI("alturaMin", 0))
        }, "quadro")
        val esq = ui.vbox()

        // linha 1: etiqueta do app, km, valor e o R$/km grande
        val l1 = ui.hbox().apply { gravity = Gravity.CENTER_VERTICAL }
        val coluna1 = ui.vbox().apply { gravity = Gravity.CENTER_HORIZONTAL }
        if (p.cpB("tag", true)) {
            val tagCor = Pecas.cor(p, "cor_tag_${a.offer.platform}") ?: p.tagCorDe(a.offer.platform)
            val clara = (Color.red(tagCor) * 299 + Color.green(tagCor) * 587 + Color.blue(tagCor) * 114) / 1000 > 160
            coluna1.addView(marcar(ui.tv(when (a.offer.platform) { "Uber" -> "UBER"; "99" -> "99"; "inDriver" -> "inDRIVE"; else -> "TESTE" }, size * 0.75f * esc("tamTag"),
                if (clara) Color.parseColor("#1B1F24") else Color.WHITE, 3, true).apply {
                background = ui.round(tagCor, 8); setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2)); maxLines = 1
            }, "tag"), LinearLayout.LayoutParams(wrap, wrap))
        }
        val stops = a.offer.stops
        if (stops > 0) coluna1.addView(marcar(ui.tv(if (stops == 1) "PARADA" else "$stops PARADAS", size * 0.42f * esc("tamParada"),
            Pecas.cor(p, "cor_parada_txt") ?: Color.WHITE, 3, true).apply {
            background = ui.round(Pecas.cor(p, "cor_parada_fundo") ?: Color.rgb(224, 16, 16), 6); setPadding(ui.dp(5), ui.dp(1), ui.dp(5), ui.dp(1)); maxLines = 1
        }, "parada"), LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = ui.dp(3) })
        var superTag: View? = null
        if (top) {
            superTag = marcar(ui.tv("⚡ SUPER", size * 0.42f * esc("tamSuper"), Pecas.cor(p, "cor_super_txt") ?: neon, 3, true).apply {
                background = ui.round(Pecas.cor(p, "cor_super_fundo") ?: ink, 6); setPadding(ui.dp(5), ui.dp(1), ui.dp(5), ui.dp(1)); maxLines = 1
            }, "super")
            coluna1.addView(superTag, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = ui.dp(3) })
        }
        if (coluna1.childCount > 0) l1.addView(coluna1, LinearLayout.LayoutParams(wrap, wrap).also { it.marginEnd = ui.dp(6) })

        fun pill(value: String, fill: Int, txt: Int, id: String, tamKey: String): View = marcar(ui.tv(value, size * esc(tamKey), txt, 3, true).apply {
            background = GradientDrawable().apply { setColor(fill); cornerRadius = ui.dpf(40f) }
            setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(5)); maxLines = 1
        }, id)
        if (p.cpB("km", true)) l1.addView(pill(String.format(br, "%.1f km", a.totalKm), Pecas.cor(p, "corKm") ?: Color.BLACK,
            Pecas.cor(p, "cor_km_txt") ?: Color.WHITE, "km", "tamKm"), LinearLayout.LayoutParams(wrap, wrap).also { it.marginEnd = ui.dp(6) })
        if (p.cpB("valor", true)) {
            val vFill = Pecas.cor(p, "cor_valor") ?: (if (top) neon else verdict)
            val vTxt = Pecas.cor(p, "cor_valor_txt") ?: (if (top || a.verdict == Verdict.YELLOW) ink else Color.WHITE)
            l1.addView(pill(String.format(br, "R$ %.2f", a.offer.value), vFill, vTxt, "valor", "tamValor"), LinearLayout.LayoutParams(wrap, wrap))
        }
        l1.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        if (p.cpB("rsKm", true)) {
            val kmCol = ui.vbox().apply { gravity = Gravity.CENTER }
            val corKm = Pecas.cor(p, "cor_rskm") ?: (if (top) neon else verdict)
            // maxLines (não singleLine): singleLine + centralizado empurrava o número para fora da coluna
            kmCol.addView(marcar(ui.tv(String.format(br, "%.2f", a.perKm), size * 2.0f * esc("tamRsKm"), corKm, 3, true).apply { maxLines = 1; includeFontPadding = false }, "rskm"),
                LinearLayout.LayoutParams(wrap, wrap))
            if (p.cpB("rsKmRotulo", true)) kmCol.addView(marcar(ui.tv("R$/km", size * 0.5f * esc("tamRotulo"), Pecas.cor(p, "cor_rotulo") ?: Color.WHITE, 2, true).apply { alpha = 0.85f }, "rotulo"),
                LinearLayout.LayoutParams(wrap, wrap))
            l1.addView(kmCol, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = ui.dp(8) })
        }
        if (l1.childCount > 1) esq.addView(l1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap))

        // saída: rua de embarque com a bolinha de piso (desligável em Peças)
        if (a.offer.pickupText.isNotBlank()) saidaLinha(ctx, ui, Destino.analisar(a.offer.pickupText, p), size, p, Destino.ehBebida(a.offer.pickupText))?.let {
            esq.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { lp -> if (esq.childCount > 0) lp.topMargin = ui.dp(gap) })
        }

        // linha 2: caixa da rua em largura total, nome grande + ícone do piso
        val dest = Destino.analisar(a.offer.destText, p, a.offer.pickupText)
        if (p.bairroOn && p.cpB("rua", true) && !dest.vazio) esq.addView(bairroCompacto(ctx, ui, dest, size, p, Pecas.cor(p, "cor_rua_fundo") ?: verdict),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { if (esq.childCount > 0) it.topMargin = ui.dp(gap) })

        frame.addView(esq, LinearLayout.LayoutParams(0, wrap, 1f))
        if (a.verdict == Verdict.GREEN && p.eqOn && p.cpB("eq", true)) {
            val lo = p.eqMinC / 100.0; val hi = maxOf(p.eqMaxC / 100.0, lo + 0.01)
            val frac = ((a.perKm - lo) / (hi - lo)).coerceIn(0.0, 1.0)
            frame.addView(marcar(Equalizador(ctx, frac, top, Pecas.cor(p, "cor_barra") ?: p.eqCor, p.eqMs.toLong()), "barra"),
                LinearLayout.LayoutParams(ui.dp(Pecas.num(p, "largEq")), ViewGroup.LayoutParams.MATCH_PARENT).also { it.marginStart = ui.dp(10) })
        }

        if (top) {
            val anim = android.animation.ValueAnimator.ofFloat(0.25f, 1f).apply {
                duration = p.topMs.toLong(); repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener {
                    val f = it.animatedValue as Float
                    frameBg.setStroke(ui.dp(moldura + 1), Color.argb((255 * f).toInt(), Color.red(neon), Color.green(neon), Color.blue(neon)))
                    superTag?.alpha = 0.35f + 0.65f * f
                }
            }
            frame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { if (!anim.isStarted) anim.start() }
                override fun onViewDetachedFromWindow(v: View) { anim.cancel() }
            })
            anim.start()
        }

        // mercado no embarque: só uma faixa vermelha fina embaixo, sem o "NÃO VOU"
        val faixaOn = dest.negra == null && (dest.mercado != null || forcar.contains("faixa")) && p.cpB("mercadoFaixa", true)
        if (faixaOn) {
            val col = ui.vbox()
            col.addView(frame)
            val corFaixa = Pecas.cor(p, "cor_faixa_fundo") ?: Color.parseColor("#B91C1C")
            val fbg = GradientDrawable().apply { setColor(corFaixa); cornerRadius = ui.dpf(16f) }
            val faixa = marcar(ui.tv("⛔ " + p.mercadoLinha1, size * 0.62f * esc("tamFaixa"), Pecas.cor(p, "cor_faixa_txt") ?: Color.WHITE, 3, true).apply {
                background = fbg; setPadding(ui.dp(12), ui.dp(5), ui.dp(12), ui.dp(5)); maxLines = 2
            }, "faixa")
            col.addView(faixa, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = ui.dp(4) })
            piscar(faixa, fbg, corFaixa, Color.parseColor("#EF4444"), false, ui)
            return col
        }
        corAviso = Pecas.cor(p, "cor_aviso_fundo") ?: Color.parseColor("#B91C1C")
        corAvisoTxt = Pecas.cor(p, "cor_aviso_txt") ?: Color.WHITE
        val tamAviso = esc("tamAviso")
        val negra = when {
            forcar.contains("aviso") -> Destino.Negra(p.avisoLinha1, p.avisoLinha2)
            dest.negra != null -> Destino.Negra(p.avisoLinha1, p.avisoLinha2)
            dest.mercado != null -> Destino.Negra(p.mercadoLinha1, p.avisoLinha2)
            p.paradasDemais(a.offer.stops) -> Destino.Negra("${a.offer.stops} PARADAS", p.avisoLinha2)
            else -> return frame
        }
        return if (p.avisoStyle == 1) cartazNegra(ctx, ui, frame, negra, size * tamAviso) else painelNegra(ctx, ui, frame, negra, size * tamAviso)
    }

    private fun montar(ctx: Context, a: Analysis, p: Prefs): View {
        if (p.compacto) return montarCompacto(ctx, a, p)
        Templates.ensure(p.template, p)
        val tpl = Templates.tpl(p.template)
        val ui = Ui(ctx)
        val verdict = when (a.verdict) {
            Verdict.GREEN -> C.GOOD
            Verdict.YELLOW -> C.MID
            Verdict.RED -> C.BAD
        }
        val theme = p.cardTheme
        val top = p.isTop(a)
        val neon = p.topCorInt
        val ink = Color.parseColor("#06210A")
        val bg = when {
            top -> neon
            theme == 0 -> Color.WHITE
            theme == 1 -> Color.parseColor("#17142A")
            else -> verdict
        }
        val fg = when {
            top -> ink
            theme == 0 -> C.TEXT
            theme == 1 -> Color.WHITE
            else -> if (a.verdict == Verdict.YELLOW) Color.parseColor("#1A1A1A") else Color.WHITE
        }
        val muted = if (theme == 0) C.MUTED else Color.argb(200, Color.red(fg), Color.green(fg), Color.blue(fg))
        val size = p.cardFont.toFloat()

        val outer = ui.vbox().apply {
            background = GradientDrawable().apply {
                if (top) {
                    orientation = GradientDrawable.Orientation.TL_BR
                    colors = intArrayOf(neon, darker(neon))
                } else setColor(bg)
                cornerRadius = ui.dpf(if (top) maxOf(22f, tpl.ovRadius.toFloat()) else tpl.ovRadius.toFloat())
                val w = if (theme == 2 && !top) 0 else maxOf(2, tpl.ovBorder + 1)
                if (w > 0) setStroke(ui.dp(w), if (top) Color.WHITE else verdict)
            }
            setPadding(ui.dp(14), ui.dp(8), ui.dp(16), ui.dp(8))
        }

        val compacto = p.compacto
        val row = ui.hbox()
        if (!compacto) p.metrics.forEach { key ->
            val col = ui.vbox()
            col.addView(ui.tv(Metrics.label(key), size * 0.55f, muted, 1))
            val vr = ui.hbox()
            val bar = View(ctx).apply {
                background = ui.round(if (theme == 2 || top) fg else Metrics.color(a, key, p), 3)
                layoutParams = LinearLayout.LayoutParams(ui.dp(4), ui.dp((size * 1.25f).toInt()))
            }
            vr.addView(bar)
            vr.addView(ui.tv(Metrics.value(a, key), size, fg, 3).apply { setPadding(ui.dp(6), 0, 0, 0) })
            col.addView(vr)
            row.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
                it.marginEnd = ui.dp(14)
            })
        }
        if (!compacto) outer.addView(row)

        val stops = a.offer.stops

        val totalRounded = Math.round(a.totalMin).toInt()
        val h = totalRounded / 60
        val m = totalRounded % 60
        val info = String.format(java.util.Locale("pt", "BR"), "%dh%02dm  •  %.1fkm", h, m, a.totalKm)
        val foot = ui.hbox()
        val badge = when (a.offer.platform) {
            "Uber" -> "UBER"
            "99" -> "99"
            "inDriver" -> "inDRIVE"
            else -> "TESTE"
        }
        val tagCor = p.tagCorDe(a.offer.platform)
        val clara = (Color.red(tagCor) * 299 + Color.green(tagCor) * 587 + Color.blue(tagCor) * 114) / 1000 > 160
        val tagTxt = if (clara) Color.parseColor("#1B1F24") else Color.WHITE
        val tagEsc = when (p.appTagSize) { 0 -> 0.55f; 1 -> 0.75f; else -> 0.95f }
        foot.addView(ui.tv(badge, size * tagEsc, tagTxt, 3).apply {
            background = ui.round(tagCor, 8, if (clara) 1 else 0, Color.parseColor("#1B1F24"))
            setPadding(ui.dp(10), ui.dp(2), ui.dp(10), ui.dp(2))
            setSingleLine(true)
        })
        if (!compacto) foot.addView(ui.tv(info, size * 0.8f, fg, 2).apply { setPadding(ui.dp(14), 0, 0, 0) })
        if (stops > 0) {
            val tag = ui.tv(if (stops == 1) "PARADA" else "$stops PARADAS", size * 0.5f, Color.WHITE, 3).apply {
                background = ui.round(Color.rgb(224, 16, 16), 4)
                setPadding(ui.dp(6), ui.dp(1), ui.dp(6), ui.dp(1))
            }
            foot.addView(tag, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = ui.dp(8) })
        }
        var superTag: View? = null
        if (top) {
            superTag = ui.tv("⚡ SUPER", size * 0.5f, neon, 3).apply {
                background = ui.round(ink, 4)
                setPadding(ui.dp(6), ui.dp(1), ui.dp(6), ui.dp(1))
            }
            foot.addView(superTag, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = ui.dp(8) })
        }
        outer.addView(foot, ui.lp(top = if (compacto) 0 else 4))

        // Equalizador: só no quadro verde. Quanto mais a corrida paga por km, mais alto sobe.
        if (a.verdict == Verdict.GREEN && p.eqOn) {
            val inner = ui.vbox()
            while (outer.childCount > 0) { val c = outer.getChildAt(0); outer.removeViewAt(0); inner.addView(c) }
            outer.orientation = LinearLayout.HORIZONTAL
            outer.addView(inner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val lo = p.eqMinC / 100.0; val hi = maxOf(p.eqMaxC / 100.0, lo + 0.01)
            val frac = ((a.perKm - lo) / (hi - lo)).coerceIn(0.0, 1.0)
            outer.addView(Equalizador(ctx, frac, top, p.eqCor, p.eqMs.toLong()), LinearLayout.LayoutParams(ui.dp(34), ViewGroup.LayoutParams.MATCH_PARENT).also {
                it.marginStart = ui.dp(12); it.topMargin = ui.dp(2); it.bottomMargin = ui.dp(2)
            })
        }

        val dest = Destino.analisar(a.offer.destText, p, a.offer.pickupText)
        val comBairro = p.bairroOn && !dest.vazio
        if (!p.showTotals && !top && !comBairro && dest.negra == null && dest.mercado == null && !p.paradasDemais(a.offer.stops)) return outer

        // Envoltório: quadro + (km total e valor) em pílulas + brilho neon quando é corrida TOP
        val box = ui.vbox().apply { setPadding(ui.dp(p.espacoCards), ui.dp(p.espacoCards), ui.dp(p.espacoCards), ui.dp(p.espacoCards)) }
        box.addView(outer)
        if (p.showTotals) {
            val pills = ui.hbox()
            fun pill(label: String, value: String, fill: Int?, txt: Int, stroke: Int): View {
                val v = ui.vbox().apply {
                    background = GradientDrawable().apply {
                        setColor(fill ?: Color.argb(215, 255, 255, 255))
                        cornerRadius = ui.dpf(40f)
                        setStroke(ui.dp(2), stroke)
                    }
                    setPadding(ui.dp(14), ui.dp(2), ui.dp(14), ui.dp(3))
                }
                if (!compacto) v.addView(ui.tv(label, size * 0.45f, txt, 3).apply { alpha = 0.8f })
                else v.setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(5))
                v.addView(ui.tv(value, size * 1.1f, txt, 3).apply { setSingleLine(true); maxLines = 1; ellipsize = null })
                return v
            }
            val br = java.util.Locale("pt", "BR")
            val preto = Color.parseColor("#111418")
            val km = pill("KM TOTAL", String.format(br, "%.1f km", a.totalKm), preto, Color.WHITE, preto)
            val valueFill = if (top) neon else if (theme == 2) verdict else verdict
            val valueTxt = if (top || a.verdict == Verdict.YELLOW) ink else Color.WHITE
            val vl = pill("VALOR", String.format(br, "R$ %.2f", a.offer.value), valueFill, valueTxt, valueFill)
            // largura natural primeiro (o valor nunca quebra em duas linhas); a sobra é dividida igual
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            pills.addView(km, LinearLayout.LayoutParams(wrap, wrap, 1f))
            pills.addView(vl, LinearLayout.LayoutParams(wrap, wrap, 1f).also { it.marginStart = ui.dp(4) })
            box.addView(pills, ui.lp(top = p.espacoCards))
        }

        if (a.offer.pickupText.isNotBlank()) saidaLinha(ctx, ui, Destino.analisar(a.offer.pickupText, p), size, p, Destino.ehBebida(a.offer.pickupText))?.let { box.addView(it, ui.lp(top = p.espacoCards)) }
        if (comBairro) box.addView(if (compacto) bairroCompacto(ctx, ui, dest, size, p, verdict) else bairroCard(ctx, ui, dest, p.bairroStyle, size, verdict), ui.lp(top = p.espacoCards))

        if (top) {
            val period = p.topMs.toLong()
            val halo = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = ui.dpf(30f)
                setStroke(ui.dp(5), neon)
            }
            box.background = halo
            val anim = android.animation.ValueAnimator.ofFloat(0.25f, 1f).apply {
                duration = period
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener {
                    val f = it.animatedValue as Float
                    halo.setStroke(ui.dp(5), Color.argb((255 * f).toInt(), Color.red(neon), Color.green(neon), Color.blue(neon)))
                    superTag?.alpha = 0.35f + 0.65f * f
                }
            }
            box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { if (!anim.isStarted) anim.start() }
                override fun onViewDetachedFromWindow(v: View) { anim.cancel() }
            })
            anim.start()
        }
        val negra = when {
            dest.negra != null -> Destino.Negra(p.avisoLinha1, p.avisoLinha2)
            dest.mercado != null -> Destino.Negra(p.mercadoLinha1, p.avisoLinha2)
            p.paradasDemais(a.offer.stops) -> Destino.Negra("${a.offer.stops} PARADAS", p.avisoLinha2)
            else -> return box
        }
        return if (p.avisoStyle == 1) cartazNegra(ctx, ui, box, negra, size) else painelNegra(ctx, ui, box, negra, size)
    }

    private val AZUL = Color.parseColor("#1D4ED8")
    /** Texto sobre a cor do semáforo: escuro no amarelo, branco nos demais. */
    private fun corSobre(fundo: Int): Int = if (fundo == C.MID) Color.parseColor("#1A1A1A") else Color.WHITE
    private val VERMELHO = Color.parseColor("#DC2626")
    private val AMBAR = Color.parseColor("#F59E0B")

    /** Pisca entre duas cores no fundo de [bg] (e na borda, se pedido) enquanto a view estiver na tela. */
    private fun piscar(v: View, bg: GradientDrawable, de: Int, para: Int, borda: Boolean, ui: Ui) {
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 500
            repeatMode = android.animation.ValueAnimator.REVERSE
            repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener {
                val f = it.animatedValue as Float
                val c = android.animation.ArgbEvaluator().evaluate(f, de, para) as Int
                bg.setColor(c)
                if (borda) bg.setStroke(ui.dp(3), Color.argb((255 * f).toInt(), 255, 90, 90))
            }
        }
        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(x: View) { if (!anim.isStarted) anim.start() }
            override fun onViewDetachedFromWindow(x: View) { anim.cancel() }
        })
        anim.start()
    }

    private fun selo(ui: Ui, txt: String, fundo: Int, cor: Int, size: Float): TextView =
        ui.tv(txt, size * 0.68f, cor, 3).apply {
            background = ui.round(fundo, 20)
            setPadding(ui.dp(12), ui.dp(4), ui.dp(12), ui.dp(4))
            maxLines = 2; maxWidth = ui.dp(240)
        }

    /** Card azul do bairro de destino nos 3 modelos (A faixa larga, B pílula fina, C placa com status). */
    private fun bairroCard(ctx: Context, ui: Ui, d: Destino.Info, estilo: Int, size: Float, fundo: Int = AZUL): View {
        val txt = corSobre(fundo)
        val nome = d.condominio ?: d.bairro ?: d.rua ?: ""
        val condo = d.condominio != null
        val roxo = Color.parseColor("#7C3AED")
        // só a RUA do destino: aparece apenas quando ela é de terra (asfalto não precisa aviso)
        val terraTxt: String? = null
        val piso = iconePiso(ctx, ui, d.pavimento, size)
        val bg = GradientDrawable().apply { setColor(fundo) }
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val nomeTv = ui.tv(nome, size * 0.95f, txt, 3).apply { maxLines = 2; maxWidth = ui.dp(270) }
        when (estilo) {
            1 -> {
                bg.cornerRadius = ui.dpf(40f)
                val r = ui.hbox().apply { background = bg; setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(6)); gravity = Gravity.CENTER_VERTICAL }
                r.addView(ui.tv(if (d.evitado) "⚠ EVITAR" else if (condo) "Condomínio" else if (d.bairro == null) "Destino" else "Bairro", size * 0.5f, txt, 2).apply { alpha = 0.9f })
                r.addView(nomeTv, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = ui.dp(8) })
                if (piso != null) r.addView(piso, LinearLayout.LayoutParams(ui.dp((size * 2.0f).toInt()), ui.dp((size * 2.0f).toInt())).also { it.marginStart = ui.dp(8) })
                if (d.evitado) piscar(r, bg, fundo, if (fundo == VERMELHO) Color.parseColor("#7F1D1D") else VERMELHO, true, ui) else if (condo) bg.setStroke(ui.dp(3), roxo)
                return r
            }
            2 -> {
                bg.cornerRadius = ui.dpf(20f)
                val r = ui.hbox().apply { background = bg; clipToOutline = true }
                val esq = ui.vbox().apply { setPadding(ui.dp(14), ui.dp(6), ui.dp(12), ui.dp(6)) }
                esq.addView(ui.tv(if (condo) "CONDOMÍNIO FECHADO" else "BAIRRO DE DESTINO", size * 0.42f, txt, 2).apply { alpha = 0.85f })
                esq.addView(nomeTv)
                val sub2 = if (condo) listOfNotNull(d.rua, d.bairro?.takeIf { it != d.condominio }).joinToString(" · ") else if (d.bairro != null) d.rua ?: "" else ""
                if (sub2.isNotBlank()) esq.addView(ui.tv(sub2, size * 0.48f, txt, 0).apply { alpha = 0.9f; maxLines = 2; maxWidth = ui.dp(270) })
                r.addView(esq, LinearLayout.LayoutParams(wrap, wrap, 1f))
                if (piso != null) r.addView(piso, LinearLayout.LayoutParams(ui.dp((size * 2.0f).toInt()), ui.dp((size * 2.0f).toInt())).also { it.gravity = Gravity.CENTER_VERTICAL; it.marginEnd = ui.dp(8) })
                val (tag, cor) = when { d.evitado -> "EVITAR" to VERMELHO; condo -> "CONDOM." to roxo; terraTxt != null -> terraTxt to AMBAR; else -> "OK" to Color.argb(70, 0, 0, 0) }
                val ladoBg = GradientDrawable().apply { setColor(cor); cornerRadii = floatArrayOf(0f, 0f, ui.dpf(20f), ui.dpf(20f), ui.dpf(20f), ui.dpf(20f), 0f, 0f) }
                val lado = ui.tv(tag, size * 0.55f, if (cor == AMBAR) Color.parseColor("#2A1600") else Color.WHITE, 3, true).apply {
                    background = ladoBg; gravity = Gravity.CENTER; setPadding(ui.dp(12), ui.dp(4), ui.dp(12), ui.dp(4)); maxLines = 3; maxWidth = ui.dp(120)
                }
                r.addView(lado, LinearLayout.LayoutParams(wrap, ViewGroup.LayoutParams.MATCH_PARENT))
                if (d.evitado) piscar(lado, ladoBg, VERMELHO, Color.parseColor("#7F1D1D"), false, ui)
                if (d.evitado) bg.setStroke(ui.dp(3), Color.parseColor("#FF5A5A"))
                return r
            }
            else -> {
                bg.cornerRadius = ui.dpf(22f)
                val r = ui.hbox().apply { background = bg; setPadding(ui.dp(14), ui.dp(8), ui.dp(16), ui.dp(8)); gravity = Gravity.CENTER_VERTICAL }
                r.addView(ui.tv(if (d.evitado) "⚠" else "📍", size * 0.8f, Color.WHITE, 2, true).apply {
                    background = ui.round(Color.argb(46, 255, 255, 255), 30)
                    layoutParams = LinearLayout.LayoutParams(ui.dp(38), ui.dp(38))
                })
                val col = ui.vbox().apply { setPadding(ui.dp(10), 0, 0, 0) }
                col.addView(ui.tv(if (d.evitado) "BAIRRO QUE VOCÊ EVITA" else if (condo) "CONDOMÍNIO FECHADO" else "DESTINO", size * 0.42f, txt, 3).apply { alpha = 0.9f })
                col.addView(nomeTv)
                val linha = ui.hbox().apply { gravity = Gravity.CENTER_VERTICAL }
                val sub3 = if (condo) listOfNotNull(d.rua, d.bairro?.takeIf { it != d.condominio }).joinToString(" · ") else if (d.bairro != null) d.rua ?: "" else ""
                if (sub3.isNotBlank()) linha.addView(ui.tv(sub3, size * 0.48f, txt, 0).apply { maxLines = 2; maxWidth = ui.dp(240) })

                if (condo && !d.evitado) bg.setStroke(ui.dp(3), roxo)
                if (linha.childCount > 0) col.addView(linha)
                r.addView(col, LinearLayout.LayoutParams(wrap, wrap, 1f))
                if (piso != null) r.addView(piso, LinearLayout.LayoutParams(ui.dp((size * 2.0f).toInt()), ui.dp((size * 2.0f).toInt())).also { it.marginStart = ui.dp(10) })
                if (d.evitado) piscar(r, bg, fundo, if (fundo == VERMELHO) Color.parseColor("#7F1D1D") else VERMELHO, true, ui)
                return r
            }
        }
    }

    /** Ícone do piso da rua de destino: terra (também para trecho de terra) ou asfalto. */
    private fun iconePiso(ctx: Context, ui: Ui, pav: String?, size: Float): View? = when (pav) {
        "terra", "misto" -> IconePiso(ctx, true, estiloIcone).apply { contentDescription = if (pav == "terra") "Rua de terra" else "Rua com trecho de terra" }
        "pavimentada" -> IconePiso(ctx, false, estiloIcone).apply { contentDescription = "Rua asfaltada" }
        else -> null
    }

    /** Destino no modo compacto: nome da rua grande, bairro menor embaixo, ícone do piso à direita. */
    private fun bairroCompacto(ctx: Context, ui: Ui, d: Destino.Info, size: Float, p: Prefs, fundo: Int? = null): View {
        val condo = d.condominio != null
        val principal = d.rua ?: d.condominio ?: d.bairro ?: ""
        val sub = if (!p.cpB("bairro", true)) "" else listOfNotNull(d.condominio?.takeIf { it != principal }, d.bairro?.takeIf { it != principal }).distinct().joinToString(" · ")
        val azul = fundo ?: AZUL
        val txt = Pecas.cor(p, "cor_rua_txt") ?: (if (fundo != null) corSobre(fundo) else Color.WHITE)
        val bg = GradientDrawable().apply { setColor(azul); cornerRadius = ui.dpf(20f) }
        val r = marcar(ui.hbox().apply { background = bg; setPadding(ui.dp(14), ui.dp(6), ui.dp(8), ui.dp(6)); gravity = Gravity.CENTER_VERTICAL }, "rua")
        val col = ui.vbox().apply { gravity = Gravity.CENTER_VERTICAL }
        col.addView(ui.tv((if (d.evitado) "⚠ " else "") + principal, size * 1.05f * Pecas.num(p, "tamRua") / 100f, txt, 3).apply { maxLines = 3; includeFontPadding = false })
        if (sub.isNotBlank()) col.addView(marcar(ui.tv(sub, size * 0.62f * Pecas.num(p, "tamBairro") / 100f, txt, 2).apply { alpha = 0.9f; maxLines = 2 }, "bairro"), ui.lp(top = 2))
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (p.cpB("icone", true)) iconePiso(ctx, ui, d.pavimento, size)?.let {
            val lado = ui.dp((size * 2.4f * Pecas.num(p, "tamIcone") / 100f).toInt())
            marcar(it, "icone")
            r.addView(it, LinearLayout.LayoutParams(lado, lado).also { lp -> lp.marginStart = ui.dp(8) })
        }
        if (d.evitado) piscar(r, bg, azul, if (azul == VERMELHO) Color.parseColor("#7F1D1D") else VERMELHO, true, ui) else if (condo) bg.setStroke(ui.dp(3), Color.parseColor("#7C3AED"))
        return r
    }

    /** Endereço de saída (embarque): nome da rua com a bolinha de piso (terra/asfalto) ao lado. Desligável em Peças. */
    private fun saidaLinha(ctx: Context, ui: Ui, ds: Destino.Info, size: Float, p: Prefs, bebida: Boolean = false): View? {
        if (!p.cpB("bolaSaida", true)) return null
        val nome = ds.rua ?: ds.bairro ?: return null
        val esc = Pecas.num(p, "tamBolaSaida") / 100f
        val txt = Pecas.cor(p, "cor_saida_txt") ?: Color.WHITE
        val bg = GradientDrawable().apply { setColor(Pecas.cor(p, "cor_saida_fundo") ?: Color.argb(205, 17, 20, 24)); cornerRadius = ui.dpf(20f) }
        val r = ui.hbox().apply { background = bg; setPadding(ui.dp(12), ui.dp(4), ui.dp(8), ui.dp(4)); gravity = Gravity.CENTER_VERTICAL }
        marcar(r, "saida")
        r.addView(ui.tv("SAÍDA", size * 0.42f * esc, txt, 3, true).apply { alpha = 0.7f; maxLines = 1 })
        r.addView(ui.tv(nome, size * 0.8f * esc, txt, 3).apply { maxLines = 1; includeFontPadding = false; ellipsize = android.text.TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.marginStart = ui.dp(8) })
        iconePiso(ctx, ui, ds.pavimento, size)?.let {
            val lado = ui.dp((size * 1.7f * esc).toInt())
            r.addView(it, LinearLayout.LayoutParams(lado, lado).also { lp -> lp.marginStart = ui.dp(8) })
        }
        // embarque ligado a bebida (conveniência, bar, adega...): cervejinha ao lado do piso
        if (bebida) r.addView(ui.tv("🍺", size * 1.5f * esc, txt, 3),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { lp -> lp.marginStart = ui.dp(6) })
        return r
    }

    private fun conteudoNegra(ui: Ui, n: Destino.Negra, size: Float, grande: Boolean): LinearLayout {
        val c = ui.vbox().apply { gravity = Gravity.CENTER_HORIZONTAL }
        c.addView(ui.tv("⛔", size * (if (grande) 2.0f else 1.4f), corAvisoTxt, 3, true))
        if (n.nome.isNotBlank()) c.addView(ui.tv(n.nome, size * (if (grande) 1.05f else 0.7f), corAvisoTxt, 3, true).apply { maxWidth = ui.dp(if (grande) 280 else 110) }, ui.lp(top = 2))
        if (n.motivo.isNotBlank()) c.addView(ui.tv(n.motivo, size * (if (grande) 1.3f else 0.9f), corAvisoTxt, 3, true).apply { maxWidth = ui.dp(if (grande) 280 else 110) })
        return c
    }

    /** Opção 1: painel vermelho grande ao lado do quadro. */
    private fun painelNegra(ctx: Context, ui: Ui, box: View, n: Destino.Negra, size: Float): View {
        val livre = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        box.measure(livre, livre)
        val tela = ctx.resources.displayMetrics.widthPixels - ui.dp(24)
        val cabeAoLado = box.measuredWidth + ui.dp(126) <= tela
        if (!cabeAoLado) {
            // não cabe ao lado: o aviso vai logo abaixo do quadro, na largura dele
            val col = ui.vbox()
            col.addView(box)
            val bg2 = GradientDrawable().apply { setColor(corAviso); cornerRadius = ui.dpf(22f) }
            val p2 = conteudoNegra(ui, n, size, false).apply { background = bg2; gravity = Gravity.CENTER; setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6)) }
            col.addView(p2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = ui.dp(3) })
            piscar(p2, bg2, corAviso, Color.parseColor("#EF4444"), true, ui)
            return col
        }
        val row = ui.hbox().apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(box)
        val bg = GradientDrawable().apply { setColor(corAviso); cornerRadius = ui.dpf(22f) }
        val painel = conteudoNegra(ui, n, size, false).apply {
            background = bg; gravity = Gravity.CENTER
            setPadding(ui.dp(10), ui.dp(14), ui.dp(10), ui.dp(14))
        }
        row.addView(painel, LinearLayout.LayoutParams(ui.dp(120), ViewGroup.LayoutParams.MATCH_PARENT).also { it.marginStart = ui.dp(3); it.topMargin = ui.dp(3); it.bottomMargin = ui.dp(3) })
        piscar(painel, bg, corAviso, Color.parseColor("#EF4444"), true, ui)
        return row
    }

    /** Opção 2: cartaz vermelho por cima do quadro; some ao tocar em "Entendi" ou depois de 6 s. */
    private fun cartazNegra(ctx: Context, ui: Ui, box: View, n: Destino.Negra, size: Float): View {
        val fr = android.widget.FrameLayout(ctx)
        fr.addView(box)
        val bg = GradientDrawable().apply { setColor(corAviso); cornerRadius = ui.dpf(28f) }
        val cartaz = conteudoNegra(ui, n, size, true).apply {
            background = bg; gravity = Gravity.CENTER
            setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16))
        }
        val ok = ui.tv("Entendi", size * 0.6f, corAviso, 3, true).apply {
            background = ui.round(Color.WHITE, 30)
            setPadding(ui.dp(22), ui.dp(8), ui.dp(22), ui.dp(8))
            setOnClickListener { cartaz.visibility = View.GONE }
        }
        cartaz.addView(ok, ui.lp(top = 10))
        cartaz.setOnClickListener { /* não fecha o quadro por baixo */ }
        fr.addView(cartaz, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        piscar(cartaz, bg, corAviso, Color.parseColor("#EF4444"), true, ui)
        cartaz.postDelayed({ cartaz.visibility = View.GONE }, 6000)
        return fr
    }

    /** Verde neon, turquesa, lima, ciano. */
    val NEONS = intArrayOf(Color.parseColor("#39FF14"), Color.parseColor("#00F5D4"), Color.parseColor("#C6FF00"), Color.parseColor("#00E5FF"))
    val NEON_NAMES = listOf("Verde neon", "Turquesa", "Lima", "Ciano")

    private fun darker(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        hsv[2] = hsv[2] * 0.78f
        return Color.HSVToColor(hsv)
    }

    /** Oferta de exemplo para a prévia e o botão de teste. */
    fun sample(p: Prefs): Analysis =
        Calc.analyze(Offer("Uber", 18.50, 1.2, 4.0, 6.8, 17.0), p)

    /** Oferta de exemplo "corrida TOP" para a prévia da configuração. */
    fun sampleTop(p: Prefs): Analysis =
        Calc.analyze(Offer("Uber", 36.0, 1.2, 4.0, 8.4, 22.0), p)
}

/** Barra vertical em blocos, como o equalizador de um rádio: acende de baixo para cima, em neon piscante. */
class Equalizador(ctx: Context, private val nivel: Double, private val noNeon: Boolean, private val neon: Int, private val ms: Long) : View(ctx) {
    private val n = 10
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val r = android.graphics.RectF()
    private val d = ctx.resources.displayMetrics.density
    private val acesos = maxOf(1, Math.ceil(nivel * n).toInt())
    private var brilho = 1f
    private val anim = android.animation.ValueAnimator.ofFloat(1f, 0.35f).apply {
        duration = ms
        repeatMode = android.animation.ValueAnimator.REVERSE
        repeatCount = android.animation.ValueAnimator.INFINITE
        addUpdateListener { brilho = it.animatedValue as Float; invalidate() }
    }

    init {
        minimumHeight = (80 * d).toInt()
        setLayerType(LAYER_TYPE_SOFTWARE, null)   // necessário para o brilho (glow)
        contentDescription = "Lucro ${Math.round(nivel * 100)}% da faixa"
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!anim.isStarted) anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: android.graphics.Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val gap = 3f * d
        val pad = 4 * d
        // fundo bem escuro para o neon saltar
        p.clearShadowLayer(); p.style = android.graphics.Paint.Style.FILL
        p.color = Color.parseColor("#05140A")
        r.set(0f, 0f, w, h); c.drawRoundRect(r, 8 * d, 8 * d, p)
        p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 1.5f * d; p.color = Color.argb(160, 255, 255, 255)
        c.drawRoundRect(r, 8 * d, 8 * d, p)
        p.style = android.graphics.Paint.Style.FILL
        val seg = (h - 2 * pad - gap * (n - 1)) / n
        for (i in 0 until n) {
            val bottom = h - pad - i * (seg + gap)
            r.set(pad, bottom - seg, w - pad, bottom)
            if (i < acesos) {
                // o bloco do topo do nível pisca mais forte; os de baixo pulsam junto, mais suave
                val topo = i == acesos - 1
                val a = if (topo) brilho else 0.65f + 0.35f * brilho
                val cor = Color.argb((255 * a).toInt(), Color.red(neon), Color.green(neon), Color.blue(neon))
                p.color = cor
                p.setShadowLayer((if (topo) 10f else 6f) * d * a, 0f, 0f, cor)
                c.drawRoundRect(r, 3 * d, 3 * d, p)
                p.clearShadowLayer()
            } else {
                p.color = Color.argb(40, 255, 255, 255)
                c.drawRoundRect(r, 3 * d, 3 * d, p)
            }
        }
    }
}

/**
 * Encaixa o quadro na tela: mede tudo no tamanho natural e, se não couber na largura
 * ou na altura disponível, reduz por igual (escala). Nada é cortado.
 */
class Encaixe(ctx: Context, private val maxW: Int, private val maxH: Int) : android.widget.FrameLayout(ctx) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val c = if (childCount > 0) getChildAt(0) else { setMeasuredDimension(0, 0); return }
        val livre = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        c.measure(livre, livre)
        val cw = c.measuredWidth.coerceAtLeast(1); val ch = c.measuredHeight.coerceAtLeast(1)
        val s = minOf(1f, maxW.toFloat() / cw, maxH.toFloat() / ch)
        c.pivotX = 0f; c.pivotY = 0f; c.scaleX = s; c.scaleY = s
        setMeasuredDimension(Math.ceil(cw * s.toDouble()).toInt(), Math.ceil(ch * s.toDouble()).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (childCount > 0) { val c = getChildAt(0); c.layout(0, 0, c.measuredWidth, c.measuredHeight) }
    }
}



/**
 * Ícone do piso da rua de destino, em 6 modelos (desenhados numa grade de 56 x 56):
 * 0 estrada em perspectiva · 1 só a letra (A / T) · 2 vista de cima · 3 placa de trânsito · 4 carrinho · 5 traço minimalista.
 */
class IconePiso(ctx: Context, private val terra: Boolean, private val estilo: Int = 0) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun cor(h: String) = Color.parseColor(h)
    private fun fill(c: Int) { p.style = Paint.Style.FILL; p.color = c }
    private fun stroke(c: Int, w: Float) { p.style = Paint.Style.STROKE; p.color = c; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND }
    private fun linha(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, p)

    override fun onDraw(c: Canvas) {
        val k = minOf(width, height) / 56f
        c.save()
        c.translate((width - 56 * k) / 2f, (height - 56 * k) / 2f)
        c.scale(k, k)
        when (estilo) {
            1 -> letra(c)
            2 -> deCima(c)
            3 -> placa(c)
            4 -> carrinho(c)
            5 -> traco(c)
            else -> estrada(c)
        }
        c.restore()
    }

    private fun estrada(c: Canvas) {
        fill(cor(if (terra) "#FFF4E5" else "#EEF2F7")); c.drawRoundRect(RectF(1f, 1f, 55f, 55f), 14f, 14f, p)
        val road = Path().apply { moveTo(23f, 9f); lineTo(33f, 9f); lineTo(49f, 49f); lineTo(7f, 49f); close() }
        fill(cor(if (terra) "#B7793F" else "#3B4250")); c.drawPath(road, p)
        if (terra) {
            stroke(cor("#7A4A1E"), 3f); linha(c, 26f, 12f, 18f, 46f); linha(c, 30f, 12f, 38f, 46f)
            fill(cor("#7A4A1E")); c.drawCircle(28f, 30f, 1.8f, p); c.drawCircle(24f, 40f, 1.8f, p); c.drawCircle(33f, 38f, 1.8f, p)
            fill(cor("#4E9A3A")); c.drawCircle(7f, 34f, 3.5f, p); c.drawCircle(49f, 30f, 3.5f, p)
        } else {
            stroke(Color.WHITE, 2.2f); linha(c, 24f, 11f, 11f, 47f); linha(c, 32f, 11f, 45f, 47f)
            stroke(cor("#FACC15"), 3f); linha(c, 28f, 13f, 28f, 19f); linha(c, 28f, 25f, 28f, 32f); linha(c, 28f, 38f, 28f, 47f)
        }
    }

    private fun letra(c: Canvas) {
        fill(cor(if (terra) "#A0582A" else "#2F3540")); c.drawCircle(28f, 28f, 26f, p)
        stroke(Color.WHITE, 3f); c.drawCircle(28f, 28f, 26f, p)
        fill(Color.WHITE); p.textSize = 30f; p.textAlign = Paint.Align.CENTER; p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(if (terra) "T" else "A", 28f, 38.5f, p)
    }

    private fun deCima(c: Canvas) {
        fill(cor(if (terra) "#B7793F" else "#2F3540")); c.drawRoundRect(RectF(2f, 2f, 54f, 54f), 12f, 12f, p)
        if (terra) {
            stroke(cor("#7A4A1E"), 4f)
            c.drawPath(Path().apply { moveTo(19f, 4f); cubicTo(13f, 18f, 25f, 30f, 17f, 52f) }, p)
            c.drawPath(Path().apply { moveTo(37f, 4f); cubicTo(31f, 18f, 43f, 30f, 35f, 52f) }, p)
            fill(cor("#8C5A2B")); listOf(9f to 14f, 47f to 22f, 27f to 27f, 10f to 40f, 46f to 44f).forEach { (x, y) -> c.drawCircle(x, y, 2.2f, p) }
        } else {
            stroke(Color.WHITE, 2.5f); linha(c, 12f, 6f, 12f, 50f); linha(c, 44f, 6f, 44f, 50f)
            stroke(cor("#FACC15"), 4f); linha(c, 28f, 8f, 28f, 17f); linha(c, 28f, 23f, 28f, 33f); linha(c, 28f, 39f, 28f, 48f)
        }
        stroke(Color.WHITE, 2.5f); c.drawRoundRect(RectF(2f, 2f, 54f, 54f), 12f, 12f, p)
    }

    private fun placa(c: Canvas) {
        if (terra) {
            c.save(); c.rotate(45f, 28f, 28f)
            fill(cor("#FFD600")); c.drawRoundRect(RectF(10f, 10f, 46f, 46f), 5f, 5f, p)
            stroke(cor("#111111"), 2.5f); c.drawRoundRect(RectF(10f, 10f, 46f, 46f), 5f, 5f, p)
            c.restore()
            stroke(cor("#111111"), 3f)
            c.drawPath(Path().apply { moveTo(14f, 32f); quadTo(18.5f, 23f, 23f, 32f); quadTo(27.5f, 23f, 32f, 32f); quadTo(36.5f, 23f, 41f, 32f) }, p)
            stroke(cor("#111111"), 2.5f); linha(c, 16f, 36f, 40f, 36f)
        } else {
            fill(cor("#1E5BB8")); c.drawRoundRect(RectF(3f, 3f, 53f, 53f), 8f, 8f, p)
            stroke(Color.WHITE, 3f); c.drawRoundRect(RectF(3f, 3f, 53f, 53f), 8f, 8f, p)
            fill(Color.WHITE); c.drawPath(Path().apply { moveTo(25f, 12f); lineTo(31f, 12f); lineTo(42f, 46f); lineTo(14f, 46f); close() }, p)
            stroke(cor("#1E5BB8"), 2.6f); linha(c, 28f, 16f, 28f, 22f); linha(c, 28f, 27f, 28f, 33f); linha(c, 28f, 38f, 28f, 44f)
        }
    }

    private fun carrinho(c: Canvas) {
        fill(cor(if (terra) "#FFF4E5" else "#EEF2F7")); c.drawCircle(28f, 28f, 26f, p)
        if (terra) {
            c.save(); c.rotate(-8f, 28f, 21f)
            fill(cor("#2F3540")); c.drawRoundRect(RectF(13f, 16f, 43f, 27f), 4f, 4f, p)
            c.restore()
            fill(cor("#111111")); c.drawCircle(19f, 29f, 4f, p); c.drawCircle(37f, 27f, 4f, p)
            stroke(cor("#A0582A"), 4f)
            c.drawPath(Path().apply { moveTo(5f, 38f); quadTo(11f, 31f, 17f, 38f); quadTo(23f, 45f, 29f, 38f); quadTo(35f, 31f, 41f, 38f); quadTo(46f, 44f, 51f, 37f) }, p)
            fill(cor("#C98A4B")); c.drawCircle(45f, 30f, 2.5f, p); c.drawCircle(49f, 25f, 1.8f, p)
        } else {
            fill(cor("#2F3540")); c.drawRoundRect(RectF(13f, 20f, 43f, 31f), 4f, 4f, p)
            fill(cor("#111111")); c.drawCircle(19f, 32f, 4f, p); c.drawCircle(37f, 32f, 4f, p)
            stroke(cor("#2F3540"), 4f); linha(c, 6f, 39f, 50f, 39f)
        }
    }

    private fun traco(c: Canvas) {
        val corT = if (terra) cor("#FFC98F") else Color.WHITE
        stroke(corT, 3.5f); linha(c, 22f, 6f, 8f, 50f); linha(c, 34f, 6f, 48f, 50f)
        if (terra) {
            fill(corT); listOf(Triple(28f, 12f, 2f), Triple(25f, 22f, 2.4f), Triple(31f, 27f, 2.4f), Triple(26f, 35f, 2.8f), Triple(32f, 42f, 2.8f), Triple(24f, 46f, 2.4f))
                .forEach { (x, y, r) -> c.drawCircle(x, y, r, p) }
        } else {
            linha(c, 28f, 8f, 28f, 16f); linha(c, 28f, 23f, 28f, 32f); linha(c, 28f, 39f, 28f, 49f)
        }
    }
}


