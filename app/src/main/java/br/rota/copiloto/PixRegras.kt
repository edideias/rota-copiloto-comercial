package br.rota.copiloto

import android.content.Context
import android.content.SharedPreferences

/**
 * Regras de detecção do aviso de Pix, editáveis na tela Ajustes > Aviso de Pix.
 * Sem ajuste salvo, cada lista vale o padrão abaixo. Cada banco pode ter frases próprias e ser ligado ou desligado.
 * Só altera a detecção: nada do que já foi registrado no app é tocado.
 */
object PixRegras {
    private const val ARQ = "copiloto"
    private const val PREF_REGRA = "pix.regra."
    private const val PREF_BANCO = "pix.banco."
    private const val VISTOS = "pix.bancos.vistos"
    private const val MAX_BANCOS = 40

    /** Padrões de cada lista. Frases são normalizadas (sem acento, minúsculas) na hora de comparar. */
    private val PADROES: Map<String, List<String>> = mapOf(
        // frases de recebimento inequívocas: abrem o aviso mesmo que o texto cite "comprovante" ou "pagamento"
        "recebido" to listOf(
            "voce recebeu", "recebeu um pix", "pix recebido", "transferencia recebida", "caiu na conta",
            "entrou na conta", "voce tem um pix"
        ),
        // sinais fracos: aceitos só se nenhuma saída aparecer
        "recebido_fraco" to listOf("recebido", "recebida", "recebeu", "recebimento", "chegou", "entrou", "creditad", "pix de"),
        // saídas inequívocas: bloqueiam sempre
        "saida" to listOf(
            "voce pagou", "voce enviou", "voce transferiu", "pix enviado", "transferencia enviada",
            "pagou o pix", "enviou um pix", "pagamento enviado", "enviado com sucesso"
        ),
        // saídas genéricas (comprovantes): bloqueiam quando não há frase forte de recebimento
        "saidas" to listOf(
            "pagamento enviado", "voce pagou", "voce enviou", "voce transferiu", "transferencia enviada",
            "pix enviado", "enviado com sucesso", "pagou o pix", "enviou um pix", "pagamento realizado",
            "comprovante de pagamento", "saiu da conta", "debitado"
        ),
        // a notificação precisa citar pelo menos uma destas palavras para ser lida
        "palavras" to listOf("pix", "transferencia"),
        // trechos que encerram o nome do pagador (comparados sem diferenciar maiúscula; os espaços contam)
        "cortes" to listOf(" do banco", " no banco", " em ", " via "),
        // palavras que, se aparecerem no nome, mostram que não era um nome
        "naonome" to listOf("pagamento", "pix", "sicredi", "comprovante", "valor", "conta", "cooperativa", "cpf", "transfer")
    )

    /** Conjunto de regras já pronto para um banco (pacote). Frases normalizadas, prontas para comparar. */
    class Conjunto(
        val recebido: List<String>,
        val recebidoFraco: List<String>,
        val saida: List<String>,
        val saidas: List<String>,
        val palavras: List<String>,
        val cortes: List<String>,
        val naoNome: List<String>
    )

    private fun sp(ctx: Context): SharedPreferences = ctx.getSharedPreferences(ARQ, Context.MODE_PRIVATE)

    private fun linhas(texto: String): List<String> = texto.split("\n").filter { it.isNotBlank() }

    /** Lista salva para [chave], ou o padrão quando nunca foi editada. */
    fun lista(ctx: Context, chave: String): List<String> {
        val salvo = sp(ctx).getString(PREF_REGRA + chave, null) ?: return PADROES.getValue(chave)
        return linhas(salvo)
    }

    /** Grava a lista [texto] (uma frase por linha). Linhas vazias são descartadas. */
    fun salvarLista(ctx: Context, chave: String, texto: String) {
        sp(ctx).edit().putString(PREF_REGRA + chave, linhas(texto).joinToString("\n")).apply()
    }

    /** Volta todas as listas gerais ao padrão e tira os ajustes de cada banco. Os bancos vistos continuam na lista. */
    fun restaurarPadroes(ctx: Context) {
        val p = sp(ctx)
        val e = p.edit()
        p.all.keys.filter { it.startsWith(PREF_REGRA) || it.startsWith(PREF_BANCO) }.forEach { e.remove(it) }
        e.apply()
    }

    private fun norm(l: List<String>): List<String> = l.map { Destino.norm(it).trim() }.filter { it.isNotEmpty() }

    /** Regras a valer para o app [pkg]: as gerais mais as frases próprias desse banco. */
    fun conjunto(ctx: Context, pkg: String): Conjunto = Conjunto(
        recebido = norm(lista(ctx, "recebido") + bancoLista(ctx, pkg, "recebido")),
        recebidoFraco = norm(lista(ctx, "recebido_fraco")),
        saida = norm(lista(ctx, "saida") + bancoLista(ctx, pkg, "saida")),
        saidas = norm(lista(ctx, "saidas")),
        palavras = norm(lista(ctx, "palavras")),
        cortes = lista(ctx, "cortes").filter { it.isNotEmpty() },
        naoNome = norm(lista(ctx, "naonome"))
    )

    // ---------------------------------------------------------------- bancos

    /** Pacotes que já mandaram notificação com palavra de Pix, mais recentes primeiro. */
    fun bancosVistos(ctx: Context): List<String> =
        sp(ctx).getString(VISTOS, "").orEmpty().split("\n").filter { it.isNotBlank() }

    /** Anota um pacote visto, para aparecer na lista de bancos. */
    fun verBanco(ctx: Context, pkg: String) {
        if (pkg.isBlank()) return
        val atuais = bancosVistos(ctx)
        if (pkg in atuais) return
        sp(ctx).edit().putString(VISTOS, (listOf(pkg) + atuais).take(MAX_BANCOS).joinToString("\n")).apply()
    }

    fun bancoAtivo(ctx: Context, pkg: String): Boolean = sp(ctx).getBoolean(PREF_BANCO + pkg + ".ativo", true)

    fun definirBancoAtivo(ctx: Context, pkg: String, ativo: Boolean) {
        sp(ctx).edit().putBoolean(PREF_BANCO + pkg + ".ativo", ativo).apply()
    }

    /** Frases próprias de um banco: tipo "recebido" (abre o aviso) ou "saida" (bloqueia). */
    fun bancoLista(ctx: Context, pkg: String, tipo: String): List<String> =
        linhas(sp(ctx).getString(PREF_BANCO + pkg + "." + tipo, "").orEmpty())

    fun salvarBancoLista(ctx: Context, pkg: String, tipo: String, texto: String) {
        sp(ctx).edit().putString(PREF_BANCO + pkg + "." + tipo, linhas(texto).joinToString("\n")).apply()
    }

    // ---------------------------------------------------------------- teste

    /** Diz, em uma frase, o que o app faria com esse texto. Não guarda nem registra o texto. */
    fun testar(ctx: Context, pkg: String, titulo: String, texto: String): String {
        val motivo = Pix.motivoRecusa(ctx, pkg, Destino.norm("$titulo $texto".replace(Regex("\\s+"), " ").trim()))
        if (motivo != null) return "Não abriria o aviso: $motivo."
        val r = Pix.ler(ctx, pkg, titulo, texto) ?: return "Não abriria o aviso."
        if (r.valor.isEmpty()) return "Abriria o aviso com o texto inteiro, porque não achou o valor."
        return "Abriria o aviso: R$ ${r.valor}" + (r.nome?.let { " de $it" } ?: "") + "."
    }
}
