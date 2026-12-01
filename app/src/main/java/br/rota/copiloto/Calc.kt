package br.rota.copiloto

import android.content.Context

enum class Verdict { GREEN, YELLOW, RED }

data class Offer(
    val platform: String,
    val value: Double,
    val pickupKm: Double,
    val pickupMin: Double,
    val tripKm: Double,
    val tripMin: Double,
    val stops: Int = 0,         // paradas no caminho (0 = nenhuma)
    val destText: String = "",  // endereço de destino como aparece na tela
    val pickupText: String = ""  // endereço de embarque como aparece na tela
)

data class Analysis(
    val offer: Offer,
    val totalKm: Double,
    val totalMin: Double,
    val perKm: Double,
    val perHour: Double,      // -1 quando o tempo não foi lido
    val profit: Double,
    val verdict: Verdict,
    val profitPerHour: Double = -1.0,
    val profitPct: Double = 0.0,
    val perMin: Double = -1.0
)

object Calc {
    fun analyze(o: Offer, p: Prefs): Analysis {
        val km = o.pickupKm + o.tripKm
        val min = o.pickupMin + o.tripMin
        val perKm = if (km > 0) o.value / km else 0.0
        val hourKnown = min > 0
        val perHour = if (hourKnown) o.value / (min / 60.0) else -1.0
        val profit = o.value - km * p.costPerKm

        val red = perKm < p.yellowKm || (hourKnown && perHour < p.yellowHour)
        val green = perKm >= p.greenKm && (!hourKnown || perHour >= p.greenHour)
        val verdict = when {
            red -> Verdict.RED
            green -> Verdict.GREEN
            else -> Verdict.YELLOW
        }
        val profitPerHour = if (hourKnown) profit / (min / 60.0) else -1.0
        val profitPct = if (o.value > 0) profit / o.value * 100.0 else 0.0
        val perMin = if (hourKnown) o.value / min else -1.0
        return Analysis(o, km, min, perKm, perHour, profit, verdict, profitPerHour, profitPct, perMin)
    }
}

/**
 * Corrida que paga bem por km (a partir do seu "bom por km") mas toma muito tempo ou vai para bairro longe do centro.
 * Devolve o motivo para o aviso, ou null quando não dispara. Só o trajeto conta (o embarque fica de fora).
 */
object Longa {
    fun motivo(a: Analysis, distCentro: Double?, p: Prefs): String? {
        if (!p.longaOn || a.perKm < p.greenKm) return null
        // fora do horário de pico o aviso fica quieto
        if (!Pico.emPico(p)) return null
        val partes = mutableListOf<String>()
        if (a.offer.tripMin >= p.longaMin) partes += "TRAJETO ${Math.round(a.offer.tripMin)} MIN"
        if (distCentro != null && distCentro >= p.longaKm) partes += "LONGE DO CENTRO"
        return partes.joinToString(" · ").ifEmpty { null }
    }
}

/** Horários de pico: duas faixas por dia, no formato "HH:MM-HH:MM". */
object Pico {
    private val FORMATO = Regex("""^\s*(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})\s*$""")

    /** Lê uma faixa; devolve (início, fim) em minutos desde meia-noite, ou null se o texto não for válido. */
    fun faixa(texto: String): Pair<Int, Int>? {
        val m = FORMATO.find(texto) ?: return null
        val (h1, m1, h2, m2) = m.destructured
        val hi = h1.toInt(); val mi = m1.toInt(); val hf = h2.toInt(); val mf = m2.toInt()
        if (hi > 23 || hf > 24 || mi > 59 || mf > 59) return null
        val ini = hi * 60 + mi
        val fim = hf * 60 + mf
        if (ini == fim) return null
        return ini to fim
    }

    /** Dentro da faixa? A faixa pode passar da meia-noite (ex.: 22:00-02:00). */
    fun dentro(agora: Int, ini: Int, fim: Int): Boolean =
        if (ini < fim) agora >= ini && agora < fim else agora >= ini || agora < fim

    /** Está num dos dois horários de pico agora (horário do celular)? */
    fun emPico(p: Prefs, relogio: java.util.Calendar = java.util.Calendar.getInstance()): Boolean {
        val agora = relogio.get(java.util.Calendar.HOUR_OF_DAY) * 60 + relogio.get(java.util.Calendar.MINUTE)
        return listOfNotNull(faixa(p.picoA), faixa(p.picoB)).any { (ini, fim) -> dentro(agora, ini, fim) }
    }
}

/** Métricas que podem aparecer no cartão. */
object Metrics {
    val ALL = listOf("km", "hora", "lucrohora", "lucro", "lucropct", "min")

    fun label(key: String) = when (key) {
        "km" -> "\$/Km"
        "hora" -> "\$/Hora"
        "lucrohora" -> "Lucro/Hora"
        "lucro" -> "Lucro"
        "lucropct" -> "Lucro %"
        else -> "\$/Min"
    }

    private val br = java.util.Locale("pt", "BR")

    fun value(a: Analysis, key: String): String = when (key) {
        "km" -> String.format(br, "%.2f", a.perKm)
        "hora" -> if (a.perHour >= 0) String.format(br, "%.2f", a.perHour) else "--"
        "lucrohora" -> if (a.perHour >= 0) String.format(br, "%.2f", a.profitPerHour) else "--"
        "lucro" -> String.format(br, "%.2f", a.profit)
        "lucropct" -> String.format(br, "%.0f%%", a.profitPct)
        else -> if (a.perMin >= 0) String.format(br, "%.2f", a.perMin) else "--"
    }

    fun color(a: Analysis, key: String, p: Prefs): Int {
        fun byKm(v: Double) = if (v >= p.greenKm) C.GOOD else if (v < p.yellowKm) C.BAD else C.MID
        fun byHour(v: Double) = if (v >= p.greenHour) C.GOOD else if (v < p.yellowHour) C.BAD else C.MID
        return when (key) {
            "km" -> byKm(a.perKm)
            "hora" -> if (a.perHour >= 0) byHour(a.perHour) else C.MUTED
            "lucrohora" -> C.PURPLE
            "lucro" -> if (a.profit > 0) C.GOOD else C.BAD
            "lucropct" -> if (a.profitPct >= 50) C.GOOD else if (a.profitPct >= 30) C.MID else C.BAD
            else -> if (a.perMin >= 0) byHour(a.perMin * 60.0) else C.MUTED
        }
    }
}

/** Configurações salvas só no aparelho. */
/** Valor "sem ajuste" dos ajustes visuais (vale o modelo escolhido). */
const val VIS_NONE = Int.MIN_VALUE

/** Ajustes do editor visual: cor (ARGB), fonte (0-4), cantos (%), texto (%). */
val VIS_KEYS = listOf(
    "bg", "surface", "text", "muted", "accent", "soft", "line",
    "good", "mid", "bad", "font", "rs", "txt"
)

class Prefs(ctx: Context, override_: android.content.SharedPreferences? = null) {
    val store: android.content.SharedPreferences =
        override_ ?: ctx.getSharedPreferences("copiloto", Context.MODE_PRIVATE)
    private val sp get() = store

    /** Grava na loja real tudo o que está num rascunho (MemPrefs). */
    fun commitFrom(draft: android.content.SharedPreferences) {
        val e = store.edit()
        for ((k, v) in draft.all) {
            when (v) {
                is String -> e.putString(k, v)
                is Int -> e.putInt(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Long -> e.putLong(k, v)
                is Float -> e.putFloat(k, v)
            }
        }
        e.apply()
    }

    private fun d(k: String, def: Double): Double = sp.getString(k, null)?.toDoubleOrNull() ?: def
    private fun putD(k: String, v: Double) { sp.edit().putString(k, v.toString()).apply() }

    var greenKm: Double
        get() = d("greenKm", 1.80)
        set(v) = putD("greenKm", v)
    var yellowKm: Double
        get() = d("yellowKm", 1.30)
        set(v) = putD("yellowKm", v)
    var greenHour: Double
        get() = d("greenHour", 35.0)
        set(v) = putD("greenHour", v)
    var yellowHour: Double
        get() = d("yellowHour", 25.0)
        set(v) = putD("yellowHour", v)
    var costPerKm: Double
        get() = d("costPerKm", 0.60)
        set(v) = putD("costPerKm", v)
    var overlayTopDp: Double
        get() {
            // altura padrão desceu para não cobrir o X (recusar) do 99; quem estava no padrão antigo desce junto, uma vez
            if (!sp.getBoolean("alturaV2", false)) {
                if (d("overlayTopDp", 80.0) <= 80.0) putD("overlayTopDp", 135.0)
                sp.edit().putBoolean("alturaV2", true).apply()
            }
            // padrão sobe um pouco (135 -> 100), sem mexer em quem já escolheu outra altura
            if (!sp.getBoolean("alturaV3", false)) {
                if (d("overlayTopDp", 100.0) == 135.0) putD("overlayTopDp", 100.0)
                sp.edit().putBoolean("alturaV3", true).apply()
            }
            return d("overlayTopDp", 100.0)
        }
        set(v) = putD("overlayTopDp", v)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) { sp.edit().putBoolean("enabled", v).apply() }
    var useUber: Boolean
        get() = sp.getBoolean("useUber", true)
        set(v) { sp.edit().putBoolean("useUber", v).apply() }
    var useInDriver: Boolean
        get() = sp.getBoolean("useInDriver", true)
        set(v) { sp.edit().putBoolean("useInDriver", v).apply() }
    var use99: Boolean
        get() = sp.getBoolean("use99", true)
        set(v) { sp.edit().putBoolean("use99", v).apply() }
    var useOcr: Boolean
        get() = sp.getBoolean("useOcr", true)
        set(v) { sp.edit().putBoolean("useOcr", v).apply() }
    var calcEnabled: Boolean
        get() = sp.getBoolean("calcEnabled", true)
        set(v) { sp.edit().putBoolean("calcEnabled", v).apply() }
    var saveShots: Boolean
        get() = sp.getBoolean("saveShots", false)
        set(v) { sp.edit().putBoolean("saveShots", v).apply() }
    var wizardDone: Boolean
        get() = sp.getBoolean("wizardDone", false)
        set(v) { sp.edit().putBoolean("wizardDone", v).apply() }

    /** Métricas do cartão, na ordem escolhida (1 a 4). */
    var metrics: List<String>
        get() = (sp.getString("metrics", null) ?: "km,hora").split(",").filter { it in Metrics.ALL }.ifEmpty { listOf("km", "hora") }
        set(v) { sp.edit().putString("metrics", v.joinToString(",")).apply() }
    /** 0 esquerda, 1 centro, 2 direita */
    var cardPos: Int
        get() = sp.getInt("cardPos", 1)
        set(v) { sp.edit().putInt("cardPos", v).apply() }
    // ---- Aparência do quadro (admin)
    /** 0 pequeno, 1 médio, 2 grande */
    var appTagSize: Int
        get() = sp.getInt("appTagSize", 2)
        set(v) { sp.edit().putInt("appTagSize", v).apply() }
    /** 0 roxo, 1 preto, 2 branco, 3 azul */
    var appTagColor: Int
        get() = sp.getInt("appTagColor", 0)
        set(v) { sp.edit().putInt("appTagColor", v).apply() }
    var paradaOn: Boolean
        get() = sp.getBoolean("paradaOn", true)
        set(v) { sp.edit().putBoolean("paradaOn", v).apply() }
    /** espessura da moldura da parada, em dp */
    var paradaEsp: Int
        get() = sp.getInt("paradaEsp", 12)
        set(v) { sp.edit().putInt("paradaEsp", v.coerceIn(4, 30)).apply() }
    /** 0 vermelho, 1 laranja, 2 rosa, 3 amarelo */
    var paradaCor: Int
        get() = sp.getInt("paradaCor", 0)
        set(v) { sp.edit().putInt("paradaCor", v).apply() }
    /** 0 lenta, 1 normal, 2 rápida */
    var paradaVel: Int
        get() = sp.getInt("paradaVel", 1)
        set(v) { sp.edit().putInt("paradaVel", v).apply() }
    /** some com o quadro assim que a oferta sai da tela */
    /** Semáforo compacto: só o essencial (etiqueta do app, barra de lucro, km, valor, destino e avisos). */
    var compacto: Boolean
        get() = true   // o semáforo é um só: o compacto
        set(@Suppress("UNUSED_PARAMETER") v) {}

    // ---- modo compacto: cada peça liga/desliga e tem tamanho, cor e espaço próprios
    fun cpB(k: String, d: Boolean) = sp.getBoolean("cp_$k", d)
    fun setCpB(k: String, v: Boolean) { sp.edit().putBoolean("cp_$k", v).apply() }
    fun cpI(k: String, d: Int) = sp.getInt("cp_$k", d)
    fun setCpI(k: String, v: Int) { sp.edit().putInt("cp_$k", v).apply() }

    /** Apps de corrida ligados para leitura, na ordem em que aparecem no app. */
    fun appsAtivos(): List<String> =
        listOfNotNull(if (useUber) "Uber" else null, if (use99) "99" else null, if (useInDriver) "inDRIVE" else null)

    /** "Uber, 99 e inDRIVE" (só os ligados), para textos. */
    fun nomesApps(): String = appsAtivos().let { l ->
        when (l.size) { 0 -> "nenhum app"; 1 -> l[0]; else -> l.dropLast(1).joinToString(", ") + " e " + l.last() }
    }

    // ---- editor visual: cores, fonte e tamanho do app inteiro. Sem ajuste = vale o modelo escolhido.
    // Usa um valor sentinela (e não remove a chave) para o rascunho de Salvar funcionar sem apagar nada.
    fun visOpt(k: String): Int? = sp.getInt("vis_$k", VIS_NONE).takeIf { it != VIS_NONE }
    fun setVis(k: String, v: Int?) { sp.edit().putInt("vis_$k", v ?: VIS_NONE).apply() }
    fun limparVisual() {
        val e = sp.edit()
        VIS_KEYS.forEach { e.putInt("vis_$it", VIS_NONE) }
        e.apply()
    }

    // ---- escuta por voz: diga a palavra e o bairro (o microfone só escuta se você ligar)
    var vozOn: Boolean
        get() = sp.getBoolean("vozOn", false)
        set(v) { sp.edit().putBoolean("vozOn", v).apply() }
    var vozPalavra: String
        get() = sp.getString("vozPalavra", "mila")?.takeIf { it.isNotBlank() } ?: "mila"
        set(v) { sp.edit().putString("vozPalavra", v).apply() }

    // ---- aviso de corrida longa ou de bairro longe do centro: laranja piscando (sem nome na tela)
    var longaOn: Boolean
        get() = sp.getBoolean("longaOn", true)
        set(v) { sp.edit().putBoolean("longaOn", v).apply() }
    /** a partir de quantos minutos de trajeto (embarque até o destino) o aviso dispara */
    var longaMin: Int
        get() = sp.getInt("longaMin", 30)
        set(v) { sp.edit().putInt("longaMin", v.coerceIn(10, 120)).apply() }
    /** a partir de quantos km em linha reta do centro o bairro do destino conta como longe */
    var longaKm: Int
        get() = sp.getInt("longaKm", 7)
        set(v) { sp.edit().putInt("longaKm", v.coerceIn(3, 20)).apply() }
    var longaCor: Int
        get() = sp.getInt("longaCor", android.graphics.Color.parseColor("#FF7A00"))
        set(v) { sp.edit().putInt("longaCor", v).apply() }
    var longaMs: Int
        get() = sp.getInt("longaMs", 380)
        set(v) { sp.edit().putInt("longaMs", v.coerceIn(70, 1500)).apply() }
    /** segundos até o aviso grande de Pix fechar sozinho; 0 = fica até tocar nele */
    var pixSegundos: Int
        get() = sp.getInt("pixSegundos", 0).coerceIn(0, 60)
        set(v) { sp.edit().putInt("pixSegundos", v.coerceIn(0, 60)).apply() }
    var pixOn: Boolean
        get() = sp.getBoolean("pixOn", true)
        set(v) { sp.edit().putBoolean("pixOn", v).apply() }

    // contador de km até o embarque e valor da corrida (só no inDRIVE)
    var contadorOn: Boolean
        get() = sp.getBoolean("contadorOn", true)
        set(v) { sp.edit().putBoolean("contadorOn", v).apply() }
    var contadorValorOn: Boolean
        get() = sp.getBoolean("contadorValorOn", true)
        set(v) { sp.edit().putBoolean("contadorValorOn", v).apply() }
    var contadorCor: Int
        get() = sp.getInt("contadorCor", android.graphics.Color.parseColor("#C15CFF"))
        set(v) { sp.edit().putInt("contadorCor", v).apply() }
    var contadorTam: Int
        get() = sp.getInt("contadorTam", 100).coerceIn(60, 200)
        set(v) { sp.edit().putInt("contadorTam", v.coerceIn(60, 200)).apply() }

    /** horários de pico: o aviso de corrida longa só aparece dentro deles */
    var picoA: String
        get() = sp.getString("picoA", "06:00-09:00") ?: "06:00-09:00"
        set(v) { sp.edit().putString("picoA", v).apply() }
    var picoB: String
        get() = sp.getString("picoB", "17:00-20:00") ?: "17:00-20:00"
        set(v) { sp.edit().putString("picoB", v).apply() }

    // ---- motel no destino: aviso rosa neon piscando
    var motelOn: Boolean
        get() = sp.getBoolean("motelOn", true)
        set(v) { sp.edit().putBoolean("motelOn", v).apply() }
    var motelTexto: String
        get() = sp.getString("motelTexto", "M")?.takeIf { it != "MOTEL" } ?: "M"
        set(v) { sp.edit().putString("motelTexto", v).apply() }
    var motelCor: Int
        get() = sp.getInt("motelCor", android.graphics.Color.parseColor("#FF1FA8"))
        set(v) { sp.edit().putInt("motelCor", v).apply() }
    var motelMs: Int
        get() = sp.getInt("motelMs", 260)
        set(v) { sp.edit().putInt("motelMs", v).apply() }
    var motelTam: Int
        get() = sp.getInt("motelTam", 100)
        set(v) { sp.edit().putInt("motelTam", v).apply() }
    var motelMoldura: Int
        get() = sp.getInt("motelMoldura", 8)
        set(v) { sp.edit().putInt("motelMoldura", v).apply() }
    var motelVibrar: Boolean
        get() = sp.getBoolean("motelVibrar", true)
        set(v) { sp.edit().putBoolean("motelVibrar", v).apply() }
    /** Seus motéis: nome ou endereço ("Rua X, 123"). */
    var motelLista: List<String>
        get() = try { val a = org.json.JSONArray(sp.getString("motelLista", "[]")); List(a.length()) { a.getString(it) } } catch (_: Exception) { emptyList() }
        set(v) { sp.edit().putString("motelLista", org.json.JSONArray(v).toString()).apply() }

    var sumirJunto: Boolean
        get() = sp.getBoolean("sumirJunto", true)
        set(v) { sp.edit().putBoolean("sumirJunto", v).apply() }

    // cores livres (escolhidas no espectro) e piscadas por barra deslizante
    var tagCorUber: Int
        get() = sp.getInt("tagCorUber", 0xFF7C3AED.toInt())
        set(v) { sp.edit().putInt("tagCorUber", v).apply() }
    var tagCor99: Int
        get() = sp.getInt("tagCor99", 0xFFEA580C.toInt())
        set(v) { sp.edit().putInt("tagCor99", v).apply() }
    var tagCorInDriver: Int
        get() = sp.getInt("tagCorInDriver", 0xFFC1F11D.toInt())
        set(v) { sp.edit().putInt("tagCorInDriver", v).apply() }
    /** Cor da etiqueta de cada plataforma: vale para o semáforo inteiro (compacto e demais peças). */
    fun tagCorDe(pf: String): Int = when (pf) {
        "Uber" -> tagCorUber
        "99" -> tagCor99
        "inDriver" -> tagCorInDriver
        else -> 0xFF9CA3AF.toInt()
    }
    var paradaCorInt: Int
        get() = sp.getInt("paradaCorInt", intArrayOf(0xFFFF1F1F.toInt(), 0xFFFF7A00.toInt(), 0xFFFF2D95.toInt(), 0xFFFFD400.toInt())[paradaCor.coerceIn(0, 3)])
        set(v) { sp.edit().putInt("paradaCorInt", v).apply() }
    var topCorInt: Int
        get() = sp.getInt("topCorInt", intArrayOf(0xFF39FF14.toInt(), 0xFF00F5D4.toInt(), 0xFFC6FF00.toInt(), 0xFF00E5FF.toInt())[topColor.coerceIn(0, 3)])
        set(v) { sp.edit().putInt("topCorInt", v).apply() }
    /** meia piscada em ms (menor = mais rápido); 70 ms é ultra rápido */
    var paradaMs: Int
        get() = sp.getInt("paradaMs", when (paradaVel) { 0 -> 900; 2 -> 250; else -> 450 })
        set(v) { sp.edit().putInt("paradaMs", v.coerceIn(70, 1500)).apply() }
    var topMs: Int
        get() = sp.getInt("topMs", when (topSpeed) { 0 -> 1500; 2 -> 480; else -> 950 })
        set(v) { sp.edit().putInt("topMs", v.coerceIn(70, 1500)).apply() }

    /** contorno na tela inteira quando a corrida é TOP */
    var telaTopOn: Boolean
        get() = sp.getBoolean("telaTopOn", true)
        set(v) { sp.edit().putBoolean("telaTopOn", v).apply() }
    var telaTopEsp: Int
        get() = sp.getInt("telaTopEsp", 4)
        set(v) { sp.edit().putInt("telaTopEsp", v.coerceIn(1, 24)).apply() }
    /** cantos do contorno, para acompanhar o formato da tela */
    var telaTopRaio: Int
        get() = sp.getInt("telaTopRaio", 28)
        set(v) { sp.edit().putInt("telaTopRaio", v.coerceIn(0, 60)).apply() }

    /** barra tipo equalizador no quadro verde: mostra o quanto a corrida paga dentro da faixa mínimo–máximo */
    var eqOn: Boolean
        get() = sp.getBoolean("eqOn", true)
        set(v) { sp.edit().putBoolean("eqOn", v).apply() }
    /** R$/km em centavos: começo e topo da barra */
    var eqMinC: Int
        get() = sp.getInt("eqMinC", Math.round(greenKm * 100).toInt())
        set(v) { sp.edit().putInt("eqMinC", v.coerceIn(10, 1990)).apply() }
    var eqMaxC: Int
        get() = sp.getInt("eqMaxC", maxOf(topMinC, eqMinC + 50))
        set(v) { sp.edit().putInt("eqMaxC", v.coerceIn(20, 2000)).apply() }

    var eqCor: Int
        get() = sp.getInt("eqCor", 0xFF39FF14.toInt())
        set(v) { sp.edit().putInt("eqCor", v).apply() }
    var eqMs: Int
        get() = sp.getInt("eqMs", 350)
        set(v) { sp.edit().putInt("eqMs", v.coerceIn(70, 1500)).apply() }

    // ---- Aviso "NÃO VOU" (lista negra e muitas paradas) e espaçamento
    var avisoLinha1: String
        get() = sp.getString("avisoLinha1", "CONDOMÍNIO") ?: "CONDOMÍNIO"
        set(v) { sp.edit().putString("avisoLinha1", v).apply() }
    var avisoLinha2: String
        get() = sp.getString("avisoLinha2", "NÃO VOU") ?: "NÃO VOU"
        set(v) { sp.edit().putString("avisoLinha2", v).apply() }
    var naoVouParadasOn: Boolean
        get() = sp.getBoolean("naoVouParadasOn", true)
        set(v) { sp.edit().putBoolean("naoVouParadasOn", v).apply() }
    var naoVouParadasMin: Int
        get() = sp.getInt("naoVouParadasMin", 2)
        set(v) { sp.edit().putInt("naoVouParadasMin", v.coerceIn(1, 6)).apply() }
    /** espaço entre o semáforo, as pílulas e o card do bairro (dp) */
    var espacoCards: Int
        get() = sp.getInt("espacoCards", 3)
        set(v) { sp.edit().putInt("espacoCards", v.coerceIn(0, 20)).apply() }

    var mercadoOn: Boolean
        get() = sp.getBoolean("mercadoOn", true)
        set(v) { sp.edit().putBoolean("mercadoOn", v).apply() }
    var mercadoLinha1: String
        get() = sp.getString("mercadoLinha1", "EMBARQUE NO MERCADO") ?: "EMBARQUE NO MERCADO"
        set(v) { sp.edit().putString("mercadoLinha1", v).apply() }

    fun paradasDemais(stops: Int) = naoVouParadasOn && stops >= naoVouParadasMin

    // ---- Destino: card do bairro, rua de terra e lista negra
    var bairroOn: Boolean
        get() = sp.getBoolean("bairroOn", true)
        set(v) { sp.edit().putBoolean("bairroOn", v).apply() }
    var avisarTerra: Boolean
        get() = sp.getBoolean("avisarTerra", true)
        set(v) { sp.edit().putBoolean("avisarTerra", v).apply() }
    /** 0 faixa larga, 1 pílula fina, 2 placa com status */
    var bairroStyle: Int
        get() = sp.getInt("bairroStyle", 0)
        set(v) { sp.edit().putInt("bairroStyle", v).apply() }
    /** 0 painel ao lado, 1 cartaz por cima */
    var avisoStyle: Int
        get() = sp.getInt("avisoStyle", 0)
        set(v) { sp.edit().putInt("avisoStyle", v).apply() }
    var avisoVibrar: Boolean
        get() = sp.getBoolean("avisoVibrar", true)
        set(v) { sp.edit().putBoolean("avisoVibrar", v).apply() }
    var bairrosEvitados: List<String>
        get() = try {
            val a = org.json.JSONArray(sp.getString("bairrosEvitados", "[]")); List(a.length()) { a.getString(it) }
        } catch (_: Exception) { emptyList() }
        set(v) { sp.edit().putString("bairrosEvitados", org.json.JSONArray(v.distinct()).toString()).apply() }
    var listaNegra: List<Destino.Negra>
        get() {
            val lida = try {
                val a = org.json.JSONArray(sp.getString("listaNegra", "[]"))
                List(a.length()) { val o = a.getJSONObject(it); Destino.Negra(o.getString("n"), o.optString("m")) }
            } catch (_: Exception) { emptyList() }
            // Lista padrão entra uma vez só; depois o que você apagar fica apagado.
            if (!sp.getBoolean("negraPadrao2", false)) {
                // atualiza os itens padrão (novos jeitos de escrever) sem mexer nos seus
                val chave = { n: Destino.Negra -> Destino.norm(n.nome.substringBefore("/")) }
                val padrao = Destino.PADRAO.associateBy(chave)
                val ja = sp.getBoolean("negraPadrao1", false)
                val atual = lida.map { n -> padrao[chave(n)]?.let { it.copy(motivo = n.motivo) } ?: n }
                val chaves = atual.map(chave).toSet()
                val junta = if (ja) atual else atual + Destino.PADRAO.filter { chave(it) !in chaves }
                sp.edit().putBoolean("negraPadrao1", true).putBoolean("negraPadrao2", true).apply()
                listaNegra = junta
                return junta
            }
            return lida
        }
        set(v) {
            val a = org.json.JSONArray()
            v.forEach { a.put(org.json.JSONObject().put("n", it.nome).put("m", it.motivo)) }
            sp.edit().putString("listaNegra", a.toString()).apply()
        }

    // ---- Destaque "corrida TOP" (verde neon piscando) + km total/valor abaixo do quadro
    var topOn: Boolean
        get() = sp.getBoolean("topOn", true)
        set(v) { sp.edit().putBoolean("topOn", v).apply() }
    /** Mínimo de R$ por km (centavos: 350 = R$ 3,50). */
    var topMinC: Int
        get() = sp.getInt("topMinC", 350)
        set(v) { sp.edit().putInt("topMinC", v.coerceIn(100, 2000)).apply() }
    /** 0 verde neon, 1 turquesa, 2 lima, 3 ciano */
    var topColor: Int
        get() = sp.getInt("topColor", 0)
        set(v) { sp.edit().putInt("topColor", v).apply() }
    /** 0 lenta, 1 normal, 2 rápida */
    var topSpeed: Int
        get() = sp.getInt("topSpeed", 1)
        set(v) { sp.edit().putInt("topSpeed", v).apply() }
    var topSomOn: Boolean
        get() = sp.getBoolean("topSomOn", true)
        set(v) { sp.edit().putBoolean("topSomOn", v).apply() }
    var topSomIni: Int      // segundo em que a música começa (corta o que vem antes)
        get() = sp.getInt("topSomIni", 0)
        set(v) { sp.edit().putInt("topSomIni", v.coerceIn(0, 600)).apply() }
    var topSomDur: Int      // quantos segundos toca
        get() = sp.getInt("topSomDur", 8)
        set(v) { sp.edit().putInt("topSomDur", v.coerceIn(1, 60)).apply() }
    var topVibrate: Boolean
        get() = sp.getBoolean("topVibrate", false)
        set(v) { sp.edit().putBoolean("topVibrate", v).apply() }
    var showTotals: Boolean
        get() = sp.getBoolean("showTotals", true)
        set(v) { sp.edit().putBoolean("showTotals", v).apply() }

    /** A oferta é "TOP"? Só dentro do verde e a partir do mínimo por km. */
    /** valor mínimo da corrida para ser TOP (centavos); abaixo disso nunca é TOP */
    var topMinValorC: Int
        get() = sp.getInt("topMinValorC", 1000)
        set(v) { sp.edit().putInt("topMinValorC", v.coerceIn(0, 20000)).apply() }

    fun isTop(a: Analysis): Boolean = topOn && a.verdict == Verdict.GREEN && a.perKm >= topMinC / 100.0 &&
        a.offer.value >= topMinValorC / 100.0

    /** Modelo visual do aplicativo (0 a 9). */
    var template: Int
        get() {
            // tela nova (modelos 6 + 3) vira o padrão uma vez; dá para voltar a outro modelo em Configurar
            if (!sp.getBoolean("homeV2", false)) sp.edit().putInt("template", 10).putBoolean("homeV2", true).apply()
            return sp.getInt("template", 10)
        }
        set(v) { sp.edit().putInt("template", v).apply() }
    /** 0 claro, 1 escuro, 2 cheio */
    var cardTheme: Int
        get() = sp.getInt("cardTheme", 1)
        set(v) { sp.edit().putInt("cardTheme", v).apply() }
    var cardFont: Int
        get() = sp.getInt("cardFont", 18)
        set(v) { sp.edit().putInt("cardFont", v.coerceIn(12, 30)).apply() }

    /** Segundos que o cartão fica na tela (0 = até tocar nele). */
    var holdSec: Int
        get() = sp.getInt("holdSec", 10)
        set(v) { sp.edit().putInt("holdSec", v).apply() }

    var termsAccepted: Boolean
        get() = sp.getBoolean("termsAccepted", false)
        set(v) { sp.edit().putBoolean("termsAccepted", v).apply() }
}
