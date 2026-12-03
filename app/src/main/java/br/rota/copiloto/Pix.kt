package br.rota.copiloto

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Aviso grande na tela quando chega um Pix recebido, de qualquer banco.
 * Reconhece pela intenção da frase ("Pix recebido", "você recebeu um Pix", "caiu na conta"...).
 * Usa o mesmo caminho do semáforo (serviço de acessibilidade), então aparece por cima de qualquer app.
 * Cada modelo tem cor, tamanho, formato, borda, piscar e efeito configuráveis na Ajuda.
 */
object Pix {
    data class Recebido(val valor: String, val nome: String?, val bruto: String)

    /** Modelo de partida: as cores e a forma iniciais. Tudo pode ser ajustado depois na Ajuda. */
    class Modelo(
        val id: Int, val nome: String,
        val fundo: String, val texto: String, val valor: String, val borda: String,
        val canto: Int, val espessura: Int
    )

    val MODELOS: List<Modelo> = listOf(
        Modelo(1, "Clássico teal", "#FFFFFF", "#0E7C6B", "#0E7C6B", "#32BCAD", 24, 3),
        Modelo(2, "Neon roxo", "#0D0716", "#E9D5FF", "#C15CFF", "#A855F7", 24, 3),
        Modelo(3, "Verde Pix", "#32BCAD", "#FFFFFF", "#FFFFFF", "#0E7C6B", 24, 4),
        Modelo(4, "Preto e dourado", "#111111", "#F5D06F", "#FFD54A", "#D4A017", 20, 4),
        Modelo(5, "Alerta vermelho", "#B00020", "#FFFFFF", "#FFFFFF", "#FF5252", 16, 5),
        Modelo(6, "Laranja vivo", "#FF7A00", "#FFFFFF", "#FFFFFF", "#FFD180", 28, 3),
        Modelo(7, "Azul noite", "#0B1F4B", "#BFDBFE", "#60A5FA", "#3B82F6", 24, 3),
        Modelo(8, "Amarelo", "#FFE600", "#111111", "#111111", "#111111", 20, 4),
        Modelo(9, "Rosa", "#FF4FA3", "#FFFFFF", "#FFFFFF", "#FFC2DF", 32, 3),
        Modelo(10, "Minimal branco", "#FFFFFF", "#6B7280", "#111827", "#E5E7EB", 12, 1),
        Modelo(11, "Verde neon", "#052E16", "#86EFAC", "#4ADE80", "#22C55E", 24, 3),
        Modelo(12, "Ciano", "#06B6D4", "#ECFEFF", "#FFFFFF", "#0891B2", 24, 3),
        Modelo(13, "Grafite", "#1F2937", "#D1D5DB", "#F9FAFB", "#6B7280", 20, 2),
        Modelo(14, "Creme", "#FFF7E6", "#92400E", "#7C2D12", "#F59E0B", 28, 4),
        Modelo(15, "Vinho", "#4A0E1F", "#FBCFE8", "#FDA4AF", "#BE123C", 20, 3),
        Modelo(16, "Branco e laranja", "#FFFFFF", "#9A3412", "#EA580C", "#FB923C", 24, 8),
        Modelo(17, "Preto e branco", "#000000", "#FFFFFF", "#FFFFFF", "#FFFFFF", 0, 2),
        Modelo(18, "Ouro claro", "#FEF3C7", "#78350F", "#B45309", "#D97706", 24, 5),
        Modelo(19, "Azul céu", "#E0F2FE", "#075985", "#0369A1", "#38BDF8", 24, 3),
        Modelo(20, "Neon ciano grande", "#020617", "#67E8F9", "#22D3EE", "#06B6D4", 36, 4),
        Modelo(21, "Roxo claro", "#F3E8FF", "#6B21A8", "#7E22CE", "#A855F7", 28, 4),
        Modelo(22, "Verde-escuro", "#064E3B", "#A7F3D0", "#FFFFFF", "#10B981", 24, 4)
    )
    val EFEITOS = listOf("Nenhum", "Brilho", "Pulso", "Tremor")

    private val VALOR = Regex("""R\$\s*([0-9]{1,3}(?:\.[0-9]{3})*,[0-9]{2}|[0-9]+,[0-9]{2})""")
    // o nome vem depois do valor, e nunca começa com "R$" ou número
    private val NOME = Regex("""(?i)\bde\s+(?!R\$|\d)([^\n\r.,;!]{3,60})""")
    private val PALAVRAS_QUE_NAO_SAO_NOME = listOf("pagamento", "pix", "sicredi", "comprovante", "valor", "conta", "cooperativa", "cpf", "transfer")
    // sinais de recebimento, na forma sem acento (ex.: "voce recebeu um pix", "pix recebido", "caiu na conta")
    // sinais fortes: frase de recebimento inequívoca (vale mesmo se o texto citar "comprovante" ou "pagamento")
    private val RECEBIDO_FORTE = listOf(
        "voce recebeu", "recebeu um pix", "pix recebido", "transferencia recebida", "caiu na conta",
        "entrou na conta", "voce tem um pix"
    )
    // sinais fracos: aceitos só se nenhuma frase de saída aparecer
    private val RECEBIDO_FRACO = listOf("recebido", "recebida", "recebeu", "recebimento", "chegou", "entrou", "creditad", "pix de")
    // saídas inequívocas: bloqueiam sempre
    private val SAIDA_FORTE = listOf(
        "voce pagou", "voce enviou", "voce transferiu", "pix enviado", "transferencia enviada",
        "pagou o pix", "enviou um pix", "pagamento enviado", "enviado com sucesso"
    )
    // saídas mais genéricas (comprovantes, pagamentos): só bloqueiam quando não há frase forte de recebimento
    private val SAIDAS = listOf(
        "pagamento enviado", "voce pagou", "voce enviou", "voce transferiu", "transferencia enviada",
        "pix enviado", "enviado com sucesso", "pagou o pix", "enviou um pix", "pagamento realizado",
        "comprovante de pagamento", "saiu da conta", "debitado"
    )
    private val handler = Handler(Looper.getMainLooper())
    private var fundo: View? = null
    private var atual: View? = null
    private val sumir = Runnable { fechar() }
    private val animacoes = mutableListOf<Animator>()
    private var ultimaChave = ""
    private var ultimaHora = 0L

    /** Lê o texto da notificação. Devolve null se não for um Pix recebido. */
    /** Diz por que a notificação não é um recebimento (null quando é). Recebe o texto já normalizado. */
    fun motivoRecusa(n: String): String? {
        if (!(n.contains("pix") || n.contains("transferencia"))) return "sem palavra de Pix"
        if (SAIDA_FORTE.any { n.contains(it) }) return "é pagamento que você enviou"
        if (RECEBIDO_FORTE.any { n.contains(it) }) return null
        if (SAIDAS.any { n.contains(it) }) return "parece saída ou comprovante"
        if (RECEBIDO_FRACO.none { n.contains(it) }) return "sem frase de recebimento"
        return null
    }

    fun ler(titulo: String, texto: String): Recebido? {
        val t = "$titulo $texto".replace(Regex("\\s+"), " ").trim()
        val n = Destino.norm(t)
        if (motivoRecusa(n) != null) return null
        // sem valor identificável: mostra a notificação inteira no aviso, para não perder o recebimento
        val achado = VALOR.find(t) ?: return Recebido("", null, t.take(160))
        val depois = t.substring(achado.range.last + 1)
        // corta antes de "do banco", "em <data>" e similares: "EDMILSON ERVILE LUCHESE do banco PICPAY em 3 de dez." -> "EDMILSON ERVILE LUCHESE"
        val nome = NOME.find(depois)?.groupValues?.get(1)?.substringBefore(" do banco")?.substringBefore(" no banco")
            ?.substringBefore(" em ")?.substringBefore(" via ")?.trim()?.takeIf { it.isNotEmpty() }
            ?.takeIf { n2 -> PALAVRAS_QUE_NAO_SAO_NOME.none { Destino.norm(n2).contains(it) } }
        return Recebido(achado.groupValues[1], nome, t)
    }

    /** Chamado pelo ouvinte de notificações. Evita repetir o mesmo aviso se o banco notificar duas vezes. */
    fun processar(ctx: Context, pkg: String, titulo: String, texto: String) {
        val t = "$titulo $texto".replace(Regex("\\s+"), " ").trim()
        val recusa = motivoRecusa(Destino.norm(t))
        val r = ler(titulo, texto)
        // log só com o nome do app e o motivo (nunca o texto, que traz nome e valor de quem pagou)
        if (recusa != "sem palavra de Pix") DebugLog.add(if (r != null) "Pix: aviso de $pkg" else "Pix: ignorado de $pkg (${recusa ?: "sem valor"})")
        if (r == null) return
        val chave = if (r.valor.isEmpty()) "bruto|" + r.bruto else r.valor + "|" + (r.nome ?: "")
        val agora = System.currentTimeMillis()
        if (chave == ultimaChave && agora - ultimaHora < 60_000L) return
        ultimaChave = chave
        ultimaHora = agora
        handler.post { mostrar(ctx.applicationContext, r) }
    }

    // ---------------------------------------------------------------- ajustes salvos

    /** Cores, tamanho, formato, piscar e efeito de cada modelo. Sem ajuste, vale o padrão do modelo. */
    class Ajustes(private val sp: SharedPreferences, val m: Modelo) {
        private fun k(c: String) = "pix.${m.id}.$c"

        var fundo: Int
            get() = sp.getInt(k("fundo"), Color.parseColor(m.fundo))
            set(v) { sp.edit().putInt(k("fundo"), v).apply() }
        var texto: Int
            get() = sp.getInt(k("texto"), Color.parseColor(m.texto))
            set(v) { sp.edit().putInt(k("texto"), v).apply() }
        var valor: Int
            get() = sp.getInt(k("valor"), Color.parseColor(m.valor))
            set(v) { sp.edit().putInt(k("valor"), v).apply() }
        var borda: Int
            get() = sp.getInt(k("borda"), Color.parseColor(m.borda))
            set(v) { sp.edit().putInt(k("borda"), v).apply() }
        /** Tamanho do valor e dos textos, em % (60 a 200). */
        var tam: Int
            get() = sp.getInt(k("tam"), 100).coerceIn(60, 200)
            set(v) { sp.edit().putInt(k("tam"), v.coerceIn(60, 200)).apply() }
        /** Formato: raio dos cantos em dp (0 = quadrado). */
        var canto: Int
            get() = sp.getInt(k("canto"), m.canto).coerceIn(0, 40)
            set(v) { sp.edit().putInt(k("canto"), v.coerceIn(0, 40)).apply() }
        /** Espessura da borda em dp (0 = sem borda). */
        var espessura: Int
            get() = sp.getInt(k("espessura"), m.espessura).coerceIn(0, 12)
            set(v) { sp.edit().putInt(k("espessura"), v.coerceIn(0, 12)).apply() }
        var piscar: Boolean
            get() = sp.getBoolean(k("piscar"), false)
            set(v) { sp.edit().putBoolean(k("piscar"), v).apply() }
        /** Tempo de cada metade do piscar, em ms. */
        var velocidade: Int
            get() = sp.getInt(k("velocidade"), 600).coerceIn(150, 2000)
            set(v) { sp.edit().putInt(k("velocidade"), v.coerceIn(150, 2000)).apply() }
        var efeito: Int
            get() = sp.getInt(k("efeito"), 0).coerceIn(0, EFEITOS.size - 1)
            set(v) { sp.edit().putInt(k("efeito"), v.coerceIn(0, EFEITOS.size - 1)).apply() }
        var logo: Boolean
            get() = sp.getBoolean(k("logo"), true)
            set(v) { sp.edit().putBoolean(k("logo"), v).apply() }
        var escurecer: Boolean
            get() = sp.getBoolean(k("escurecer"), true)
            set(v) { sp.edit().putBoolean(k("escurecer"), v).apply() }

        /** Volta este modelo às cores e formas originais. */
        fun restaurar() {
            val e = sp.edit()
            listOf("fundo", "texto", "valor", "borda", "tam", "canto", "espessura", "piscar", "velocidade", "efeito", "logo", "escurecer")
                .forEach { e.remove(k(it)) }
            e.apply()
        }
    }

    private fun store(ctx: Context): SharedPreferences = ctx.getSharedPreferences("copiloto", Context.MODE_PRIVATE)
    fun modeloId(ctx: Context): Int = store(ctx).getInt("pix.modelo", 1)
    fun modelo(ctx: Context): Modelo = MODELOS.firstOrNull { it.id == modeloId(ctx) } ?: MODELOS[0]
    fun ajustes(ctx: Context): Ajustes = Ajustes(store(ctx), modelo(ctx))
    fun trocarModelo(ctx: Context, delta: Int) {
        val n = MODELOS.size
        val i = MODELOS.indexOfFirst { it.id == modeloId(ctx) }.coerceAtLeast(0)
        store(ctx).edit().putInt("pix.modelo", MODELOS[((i + delta) % n + n) % n].id).apply()
    }

    // ---------------------------------------------------------------- aviso na tela

    fun mostrar(ctx: Context, r: Recebido) {
        vibrar(ctx)
        val servico = CopilotService.instance
        if (servico == null) {
            // sem o serviço de acessibilidade ligado não dá para desenhar por cima: vai a notificação de alta prioridade
            Notificador.avisarPix(ctx, r)
            return
        }
        fechar()
        val dp = servico.resources.displayMetrics.density
        val wm = servico.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val a = ajustes(servico)
        val f = a.tam / 100f
        val poppinsSemi = servico.resources.getFont(R.font.poppins_semibold)
        val poppinsBold = servico.resources.getFont(R.font.poppins_bold)
        val poppinsMedio = servico.resources.getFont(R.font.poppins_medium)

        val card = LinearLayout(servico).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                setColor(a.fundo)
                cornerRadius = a.canto * dp
                if (a.espessura > 0) setStroke((a.espessura * dp).toInt(), a.borda)
            }
            setPadding((20 * dp).toInt(), (24 * dp).toInt(), (20 * dp).toInt(), (26 * dp).toInt())
            if (a.logo) {
                addView(
                    ImageView(servico).apply {
                        setImageResource(R.drawable.pix_logo)
                        contentDescription = "Pix"
                    },
                    LinearLayout.LayoutParams((34 * dp).toInt(), (34 * dp).toInt()).apply { bottomMargin = (6 * dp).toInt() }
                )
            }
            addView(texto(servico, "PIX RECEBIDO", 14f * f, poppinsSemi, a.texto, 0.12f))
            if (r.valor.isEmpty()) {
                // sem valor no texto: mostra a notificação do banco inteira, grande e legível
                addView(texto(servico, r.bruto, 22f * f, poppinsSemi, a.texto, 0f))
            } else {
                // cifrão menor, valor grande em negrito
                addView(LinearLayout(servico).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    addView(texto(servico, "R$", 30f * f, poppinsSemi, a.valor, 0f).apply { setPadding(0, (8 * dp).toInt(), (4 * dp).toInt(), 0) })
                    addView(texto(servico, r.valor, 84f * f, poppinsBold, a.valor, 0f))
                })
            }
            if (r.nome != null) {
                addView(texto(servico, "de ${r.nome}", 20f * f, poppinsMedio, a.texto, 0f))
            }
        }

        // fundo escurecido atrás do cartão (se configurado), para o cartão não se confundir com a tela do app
        val escurecer = View(servico).apply { setBackgroundColor(Color.parseColor("#8C000000")) }
        val lpFundo = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        // o aviso fica na tela até o toque; só some sozinho se o tempo configurado for maior que zero
        card.isClickable = true
        card.setOnClickListener { fechar() }

        val lp = WindowManager.LayoutParams(
            (servico.resources.displayMetrics.widthPixels - (24 * dp).toInt()), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        try {
            if (a.escurecer) {
                wm.addView(escurecer, lpFundo)
                fundo = escurecer
            }
            wm.addView(card, lp)
            atual = card
            iniciarEfeitos(card, a, dp)
            handler.removeCallbacks(sumir)
            val sozinho = store(servico).getInt("pixSegundos", 0).coerceIn(0, 60)
            if (sozinho > 0) handler.postDelayed(sumir, sozinho * 1000L)
        } catch (e: Exception) {
            atual = null
            Notificador.avisarPix(ctx, r)
        }
    }

    /** Efeitos e piscar do cartão. Tudo parado quando o aviso fecha. */
    private fun iniciarEfeitos(v: View, a: Ajustes, dp: Float) {
        val anim = mutableListOf<Animator>()
        when (a.efeito) {
            1 -> { // brilho: sombra colorida em volta do cartão
                v.elevation = 24 * dp
                if (Build.VERSION.SDK_INT >= 28) {
                    v.outlineSpotShadowColor = a.borda
                    v.outlineAmbientShadowColor = a.borda
                }
            }
            2 -> anim.add(ObjectAnimator.ofPropertyValuesHolder(v,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.05f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.05f)
            ).apply { duration = 700; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE })
            3 -> anim.add(ObjectAnimator.ofFloat(v, "translationX", -10 * dp, 10 * dp).apply {
                duration = 90; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
            })
        }
        if (a.piscar) {
            anim.add(ObjectAnimator.ofFloat(v, "alpha", 1f, 0.15f).apply {
                duration = a.velocidade.toLong(); repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
            })
        }
        anim.forEach { it.start() }
        animacoes.addAll(anim)
    }

    private fun texto(ctx: Context, t: String, sp: Float, fonte: Typeface, cor: Int, espaco: Float): TextView =
        TextView(ctx).apply {
            text = t
            setTextColor(cor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp)
            typeface = fonte
            gravity = Gravity.CENTER
            letterSpacing = espaco
            includeFontPadding = false
        }

    private fun vibrar(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val v = ctx.getSystemService(Vibrator::class.java) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 800), -1))
    }

    fun fechar() {
        handler.removeCallbacks(sumir)
        animacoes.forEach { it.cancel() }
        animacoes.clear()
        val v = atual
        val f = fundo
        atual = null
        fundo = null
        val wm = (v ?: f)?.context?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        try { if (v != null) wm.removeViewImmediate(v) } catch (_: Exception) {}
        try { if (f != null) wm.removeViewImmediate(f) } catch (_: Exception) {}
    }
}
