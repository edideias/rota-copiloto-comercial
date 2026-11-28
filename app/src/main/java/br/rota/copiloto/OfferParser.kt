package br.rota.copiloto

/**
 * Transforma os textos da tela em uma [Offer].
 *
 * É a parte que mais depende do layout do Uber/99. Se o app mudar a tela e a
 * leitura falhar, é só aqui (e em REQUIRE_ACCEPT_WORD no CopilotService) que
 * precisa mexer. O log de depuração mostra exatamente o que foi lido.
 */
object OfferParser {

    // Aceita "R$23,00", "R$ 10,38" e também "R$ | 10,38" (quando o app separa em dois textos).
    // O OCR às vezes lê o "$" gigante como "S" ou "5" ("RS25,10"): também vale.
    private val moneyRx = Regex("""R\s?[${'$'}S5s]\s*(?:\|\s*)?(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:[,.]\d{2})?)(?![\d])""")

    // Distância em km OU metros ("806 m" vira 0,806 km). "min" nunca é confundido com "m".
    private const val DIST = """(\d+(?:[.,]\d+)?)\s*(km|m)(?![a-zA-Z])"""
    // Tempo "23 min" ou "1 h 05 min"
    private const val TEMPO = """(?:(\d+)\s*h\s*)?(\d+)\s*min"""

    // "4 min (1,2 km)"  |  "4 min • 800 m"  |  "1 h 05 min (25 km)"
    private val minKmRx = Regex(TEMPO + """[^\d]{0,12}?""" + DIST, RegexOption.IGNORE_CASE)

    // "1,2 km (4 min)"  |  "800 m • 4 min"
    private val kmMinRx = Regex(DIST + """[^\d]{0,12}?""" + TEMPO, RegexOption.IGNORE_CASE)

    private val kmOnlyRx = Regex(DIST, RegexOption.IGNORE_CASE)
    private val minOnlyRx = Regex(TEMPO, RegexOption.IGNORE_CASE)

    // "R$1,47/km" que o próprio 99 mostra: serve para conferir a distância lida.
    private val perKmRx = Regex("""R\s?[${'$'}S5]\s*(\d+(?:[,.]\d{1,2})?)\s*/\s*km""", RegexOption.IGNORE_CASE)

    private fun dist(v: String, unit: String): Double =
        num(v) / (if (unit.equals("m", true)) 1000.0 else 1.0)
    private fun mins(h: String, m: String): Double =
        (if (h.isEmpty()) 0.0 else h.toDouble() * 60.0) + m.toDouble()

    private data class Pair(val start: Int, val end: Int, val km: Double, val min: Double)

    private val stopsRx = Regex("""(\d+)\s*parada""", RegexOption.IGNORE_CASE)

    /** "1 parada(s)", "2 paradas" ou "Taxa de parada" => ha parada no caminho. */
    private fun readStops(text: String): Int {
        val n = stopsRx.find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (n != null && n > 0) return n
        return if (text.contains("taxa de parada", ignoreCase = true)) 1 else 0
    }

    private val marcaUber = Regex("""(?i)tenho interesse|uber ?x|uber ?comfort|uber ?black|uber ?flash|uber ?moto|est\. de r\$|\d+\s*minutos""")
    private val marca99 = Regex("""(?i)aceitar por|negocia|n[aã]o afeta a ta|99 ?pop|99 ?comfort|parada\(s\)|\+?\d+ corridas|perfil premium|pgto\. no app""")

    private val marcaInDriver = Regex("""(?i)pedido de viagem|ofere[cç]a sua tarifa|pre[cç]o justo|aceitar por r\$\s*[\d.]+(?![\d,])\s*(?:\||$)|r\$\s*\d+(?:[,.]\d)?\s*/km\s*~""")

    /** Qual app mostrou a oferta, pelo próprio texto da tela (Uber, 99 e inDriver podem estar abertos juntos). */
    fun platformOf(text: String, padrao: String): String {
        val u = marcaUber.findAll(text).count()
        val n = marca99.findAll(text).count()
        val i = marcaInDriver.findAll(text).count()
        if (padrao == "inDriver" && u == 0) return "inDriver"
        if (i > 0 && i >= u && i >= n && Regex("""(?i)ofere[cç]a sua tarifa|pedido de viagem|pre[cç]o justo""").containsMatchIn(text)) return "inDriver"
        return when { u > n -> "Uber"; n > u -> "99"; else -> padrao }
    }

    // inDriver: "A Rua X 1890 (Bairro)" = embarque, "B Rua Y, 109 (Bairro, Campo Grande - MS)" = destino
    private val enderecoB = Regex("""(?:^|\|)\s*B\s+([^|]{6,140})""")
    private val enderecoA = Regex("""(?:^|\|)\s*A\s+([^|]{6,140})""")
    private fun limpaEnderecoInDriver(e: String) =
        e.replace(Regex("""\s*\(\s*"""), ", ").replace(Regex("""\s*\)\s*"""), " ")
            .replace(Regex("""\s*-\s*MS\b"""), "").replace(Regex("""\s+"""), " ").trim(' ', ',')
    // sem o "A"/"B" separado por "|": pega o endereço até o parêntese do bairro (e para antes de B / Aceitar / preço)
    private val enderecoA2 = Regex("""(?<![\p{L}\d])A\s+((?:(?!\sB\s)[^()]){3,80}\([^()]{0,60}\))""")
    private val enderecoB2 = Regex("""(?<![\p{L}\d])B\s+([^()]{3,80}\([^()]{0,80}\))""")
    private fun readEnderecoInDriver(text: String, rx: Regex): String =
        rx.find(text)?.groupValues?.get(1)?.let { limpaEnderecoInDriver(it) } ?: ""

    private val inicioRua = Regex("""(?i)(?<![\p{L}])(?:rua|avenida|av\.?|travessa|alameda|estrada|rodovia|pra[cç]a|beco|viela|r\.)\s""")

    /** Sem os "A"/"B" (ficam no mapa): os dois endereços são as duas últimas "Rua/Avenida…" antes do botão Aceitar. */
    private fun enderecosInDriver(text: String): kotlin.Pair<String, String> {
        val fim = Regex("""(?i)aceitar por|ofere[cç]a sua|\bfechar\b""").find(text)?.range?.first ?: text.length
        val corpo = text.substring(0, fim).replace(Regex("""\s*\|\s*"""), " ")
        val ini = inicioRua.findAll(corpo).map { it.range.first }.toList()
        if (ini.isEmpty()) return kotlin.Pair("", "")
        val d = limpaEnderecoInDriver(corpo.substring(ini.last()))
        val e = if (ini.size >= 2) limpaEnderecoInDriver(corpo.substring(ini[ini.size - 2], ini.last())) else ""
        return kotlin.Pair(e, d)
    }

    /** O OCR troca "1" por "l"/"I" no meio de número ("1l.7 km" = 11.7 km). */
    private fun consertaDigitos(t: String) =
        t.replace(Regex("""(?<![A-Za-z\d])[lI](?=\d+[.,]\d)"""), "1")          // "l2.5 km" = 12.5 km
            .replace(Regex("""(?<![A-Za-z\d])[lI](\d)(?=\s*km\b)"""), "1.$1")   // "l9 km" = 1.9 km (OCR perdeu o ponto)
            .replace(Regex("""(?<=\d)[lI](?=[.,]?\d)"""), "1").replace(Regex("""(?<=\d[.,])[lI](?=\s*km)"""), "1")

    fun parse(platform: String, texto: String): Offer? {
        val text = consertaDigitos(texto)
        val o = parseBase(platform, text) ?: return null
        val s = readStops(text)
        if (platform == "inDriver") {
            val (e0, d0) = enderecosInDriver(text)
            val d = readEnderecoInDriver(text, enderecoB).ifEmpty { readEnderecoInDriver(text, enderecoB2) }.ifEmpty { d0 }
            val e = readEnderecoInDriver(text, enderecoA).ifEmpty { readEnderecoInDriver(text, enderecoA2) }.ifEmpty { e0 }
            return o.copy(stops = o.stops, destText = d.ifEmpty { readDest(text) }, pickupText = e.ifEmpty { readPickup(text) })
        }
        return o.copy(stops = if (s > 0) s else o.stops, destText = readDest(text), pickupText = readPickup(text))
    }

    private val fimDest = Regex("""(?i)aceitar|recusar|tenho interesse|n[aã]o tenho|tentando|selecionar|confirmar|R\$|\bvoltar\b|\bverificad|corridas|\buberx\b|\bcomfort\b|★""")

    private val fimEmbarque = Regex("""(?i)\d[,.]\d{1,2}\s*\(|\bverificad|\d+\s*parada|aceitar|tenho interesse|★|R\$|perfil premium|passageiro novo""")

    /** Texto entre o primeiro "x min (y km)" e o segundo: é o endereço de embarque. */
    fun readPickup(text: String): String {
        val todos = (minKmRx.findAll(text) + kmMinRx.findAll(text)).sortedBy { it.range.first }.toList()
        val inicios = todos.map { it.range.first }.distinct()
        if (inicios.size < 2) return ""
        val primeiro = todos.first()
        val segundo = todos.firstOrNull { it.range.first > primeiro.range.last } ?: return ""
        var e = text.substring(primeiro.range.last + 1, segundo.range.first)
        fimEmbarque.find(e)?.let { e = e.substring(0, it.range.first) }
        e = e.replace(Regex("""\s*\|\s*"""), " ").replace(Regex("""^[\s,)•·]+|[\s,•·(]+$"""), "")
        return e.replace(Regex("""\s+"""), " ").take(180)
    }

    /** Texto logo depois do último "x min (y km)": é o endereço de destino. */
    fun readDest(text: String): String {
        val todos = (minKmRx.findAll(text) + kmMinRx.findAll(text)).toList()
        // Só existe destino quando a tela mostra os dois trechos (até o passageiro e a corrida).
        // Com um trecho só, o endereço seria o de partida: melhor não mostrar nada.
        val inicios = todos.map { it.range.first }.distinct()
        if (inicios.size < 2) return ""
        val ultimo = todos.maxByOrNull { it.range.last } ?: return ""
        var d = text.substring(ultimo.range.last + 1)
        fimDest.find(d)?.let { d = d.substring(0, it.range.first) }
        // linhas do mesmo endereço ("..., 4747, Vila" + "Planalto, Campo Grande") voltam a ser uma frase
        d = d.replace(Regex("""\s*\|\s*"""), " ").replace(Regex("""^[\s,)•·]+|[\s,•·]+$"""), "")
        return d.replace(Regex("""\s+"""), " ").take(180)
    }

    private fun parseBase(platform: String, text: String): Offer? {
        val lidos = readValues(text)
        if (lidos.isNotEmpty()) {
            var lido = lidos[0]
            // Vários R$ na tela (promoção "Ganhe R$3,00 a R$8,00", "R$2,29 a mais"...): vale o que fecha com o "R$/km" e a distância da própria tela.
            val ref = perKmRx.find(text)?.groupValues?.get(1)?.let { num(it) }
            val total = parseCom(platform, text, 1.0)?.let { it.pickupKm + it.tripKm } ?: 0.0
            if (lidos.size > 1 && ref != null && ref > 0.0 && total > 0.0) {
                lido = lidos.minByOrNull { Math.abs(it / ref - total) / total } ?: lido
            }
            return parseCom(platform, text, lido)
        }
        // Valor ilegível no OCR: o 99 mostra "R$ x/km", então valor = R$/km × distância total.
        val ref = perKmRx.find(text)?.groupValues?.get(1)?.let { num(it) } ?: return null
        val o = parseCom(platform, text, 1.0) ?: return null
        val total = o.pickupKm + o.tripKm
        if (ref <= 0.0 || total <= 0.0) return null
        return o.copy(value = Math.round(ref * total * 100.0) / 100.0)
    }

    private fun parseCom(platform: String, text: String, value: Double): Offer? {

        val pairs = ArrayList<Pair>()
        for (m in minKmRx.findAll(text)) {
            pairs.add(Pair(m.range.first, m.range.last, dist(m.groupValues[3], m.groupValues[4]), mins(m.groupValues[1], m.groupValues[2])))
        }
        for (m in kmMinRx.findAll(text)) {
            pairs.add(Pair(m.range.first, m.range.last, dist(m.groupValues[1], m.groupValues[2]), mins(m.groupValues[3], m.groupValues[4])))
        }
        pairs.sortBy { it.start }
        val chosen = ArrayList<Pair>()
        for (p in pairs) {
            if (chosen.isEmpty() || p.start > chosen.last().end) chosen.add(p)
        }

        if (chosen.size >= 2) {
            val a = chosen[0]
            val b = chosen[1]
            return confere(text, valid(Offer(platform, value, a.km, a.min, b.km, b.min)))
        }

        // Plano B: lê km e minutos soltos, na ordem em que aparecem.
        val kms = kmOnlyRx.findAll(text).map { dist(it.groupValues[1], it.groupValues[2]) }.toList()
        val mins = minOnlyRx.findAll(text).map { mins(it.groupValues[1], it.groupValues[2]) }.toList()
        return confere(text, when {
            kms.size >= 2 && mins.size >= 2 ->
                valid(Offer(platform, value, kms[0], mins[0], kms[1], mins[1]))
            chosen.size == 1 ->
                valid(Offer(platform, value, 0.0, 0.0, chosen[0].km, chosen[0].min))
            kms.size == 1 ->
                valid(Offer(platform, value, 0.0, 0.0, kms[0], mins.firstOrNull() ?: 0.0))
            else -> null
        })
    }

    /**
     * Se a tela mostra "R$ x/km" (como o 99 faz), a distância total tem que bater com valor ÷ (R$/km).
     * Quando a leitura foge mais de 15%, a distância é corrigida por essa referência.
     */
    private fun confere(text: String, o: Offer?): Offer? {
        if (o == null) return null
        if (o.value == 1.0) return o
        val ref = perKmRx.find(text)?.groupValues?.get(1)?.let { num(it) } ?: return o
        if (ref <= 0.0) return o
        val esperado = o.value / ref
        val lido = o.pickupKm + o.tripKm
        if (lido <= 0.0 || Math.abs(lido - esperado) / esperado <= 0.15) return o
        if (esperado > 500.0) return o
        val f = esperado / lido
        return o.copy(pickupKm = o.pickupKm * f, tripKm = o.tripKm * f)
    }

    private fun valid(o: Offer): Offer? {
        if (o.value <= 0.0) return null
        if (o.pickupKm + o.tripKm <= 0.0) return null
        if (o.pickupKm + o.tripKm > 500.0) return null
        return o
    }

    /** Primeiro valor em R$ que não seja "por km" / "por hora". */
    private val acceptRx = Regex("""aceitar\s*por\s*R\$\s*(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:,\d{1,2})?)""", RegexOption.IGNORE_CASE)

    private fun readValue(text: String): Double? = readValues(text).firstOrNull()

    /** Contextos que NÃO são o preço da corrida: promoção/bônus, faixa "R$3 a R$8", "a mais por corrida", tarifa base. */
    private val promoAntes = Regex("""(ganhe|ganhos?|b[oô]nus|extra|promo\w*|at[eé]|meta|garanta|receba|adicional|tarifa|incentivo|din[aâ]mic\w*)\W{0,12}$|\d\s+a\s*$""", RegexOption.IGNORE_CASE)
    private val promoDepois = Regex("""^\s*(a\s+R\s?[${'$'}S5]|a\s+mais|de\s+b[oô]nus|extra|de\s+ganho|tarifa|por\s+corrida)""", RegexOption.IGNORE_CASE)

    /** Todos os valores em R$ da tela que podem ser o preço da corrida, na ordem em que aparecem. */
    private fun readValues(text: String): List<Double> {
        // "Aceitar por R$17,19" e o valor real da oferta: tem prioridade sobre qualquer outro R$.
        acceptRx.find(text)?.groupValues?.get(1)?.replace(".", "")?.replace(",", ".")?.toDoubleOrNull()?.let { if (it > 0.0) return listOf(it) }
        val text = text.replace(Regex("""(R\s?[${'$'}S5]\s*\d+[,.]\d)[Oo]""")) { it.groupValues[1] + "0" }
        val out = ArrayList<Double>()
        val ruins = ArrayList<Double>()
        for (m in moneyRx.findAll(text)) {
            val after = text.substring(m.range.last + 1, minOf(text.length, m.range.last + 9)).lowercase()
            if (after.contains("/km") || after.contains("/h") || after.trimStart().startsWith("por ")) continue
            val g = m.groupValues[1]
            // "25,10" e "1.250,00" (vírgula decimal); "25.10" quando o OCR troca a vírgula por ponto
            val v = (if (g.contains(",") || !Regex("""\.\d{2}$""").containsMatchIn(g)) g.replace(".", "").replace(",", ".") else g).toDoubleOrNull() ?: continue
            if (v <= 0.0) continue
            val antes = text.substring(maxOf(0, m.range.first - 20), m.range.first)
            val depois = text.substring(m.range.last + 1, minOf(text.length, m.range.last + 22))
            if (promoAntes.containsMatchIn(antes) || promoDepois.containsMatchIn(depois)) ruins.add(v) else out.add(v)
        }
        // se só sobrou "promoção" (tela estranha), não inventa preço: devolve vazio
        return out
    }

    private fun num(s: String): Double = s.replace(",", ".").toDouble()
}
