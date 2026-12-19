package com.hazia.tesoriere.ui.text

import com.hazia.tesoriere.model.StoredLabels
import com.hazia.tesoriere.ui.state.CadenceChoice

/** Italian, as the mockups word it (SPEC R07, R16). */
object It : Strings {
    private fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

    /** `a dicembre`, `ad agosto`: "a" becomes "ad" before a vowel. */
    private fun a(word: String) = if (word.firstOrNull()?.lowercaseChar()?.let { it in "aeiou" } == true) "ad $word" else "a $word"

    /** `del 9 dic`, `dell’8 dic`, `dell’11 dic`, `del 1° dic`: the article elides before 8 and 11, read with a vowel. */
    private fun del(day: String) = if (elides(day)) "dell’$day" else "del ${first(day)}"

    /** `il 18 dicembre`, `l’8 marzo`, `il 1° gennaio`. */
    private fun il(day: String) = if (elides(day)) "l’$day" else "il ${first(day)}"

    /** The first of a month is written `1°`. */
    private fun first(day: String) = if (day == "1" || day.startsWith("1 ")) "1°" + day.removePrefix("1") else day

    private fun elides(day: String) = day.startsWith("8") || day.startsWith("11 ") || day == "11"

    override val appName = "Tesoriere"

    override val thisMonth = "Questo mese"
    override val ledger = "Registro"
    override val plan = "Piano"
    override val reports = "Resoconti"
    override val settings = "Impostazioni"

    override val savings = "Risparmi"
    override val review = "Rivedi"
    override val import = "Importa"
    override val bankStatement = "Estratto conto"
    override val addPayment = "Aggiungi pagamento"
    override val spentAgainstPlan = "Speso rispetto al piano"
    override val latestInLedger = "Ultimi nel registro"
    override fun receiptsWaiting(n: Int) = if (n == 0) "Nessuno scontrino in attesa" else "${n(n, "scontrino", "scontrini")} in attesa"
    override fun fromChatelaineLast(day: String) = "Da Chatelaine, l’ultimo ${del(day)}"
    override fun lastImportedFor(month: String) = "Ultimo importato: $month"
    override val noReceiptFolderChosen = "Nessuna cartella scontrini scelta"
    override val choose = "Scegli"
    override val receiptFolderNotFound = "Cartella scontrini non trovata"
    override val chooseAgain = "Scegli di nuovo"
    override val show = "Mostra"
    override val filesStayInFolder = "Restano nella cartella; non è stato registrato nulla."
    override val filesNotTaken = "File non presi"
    override val filesNotTakenNote = "Questi file restano nella cartella e non è stato registrato nulla."
    override val cannotBeRead = "Non si può leggere"
    override fun folderGone(folder: String) = "$folder non c’è più o non è più consentita. Nessuno scontrino è stato registrato."
    override fun filesNotTakenCount(n: Int) = "$n file ${if (n == 1) "non preso" else "non presi"}"
    override fun folderFiles(n: Int) = "$n file della cartella scontrini"
    override fun needsNewerFormat(version: Int) = "Serve un Tesoriere più recente: formato $version"
    override fun inCurrency(file: String, profile: String) = "In $file; questo Profilo è in $profile"
    override fun savingsLine(held: String, goals: Int, coverageDays: Int?) = listOfNotNull(
        if (goals > 0) "$held messi da parte in ${n(goals, "obiettivo", "obiettivi")}" else null,
        coverageDays?.let { "copre circa ${days(it)}" },
    ).joinToString(" · ")
    override fun of(plan: String) = "di $plan"
    override fun amountOf(spent: String, plan: String) = "$spent di $plan"

    override val close = "Chiudi"
    override val later = "Dopo"
    override val from = "Da"
    override val fromChatelaine = "Da Chatelaine"
    override val addAsCategory = "Aggiungi come categoria"
    override val linkToCategory = "Collega a una categoria"
    override val recordsAs = "Si registra come"
    override val closeThisReceipt = "Chiudere questo scontrino?"
    override val stayInReview = "Resta nella revisione"
    override val closeAndLose = "Chiudi e perdi le modifiche"
    override val receiptWord = "scontrino"
    override val receiptAndBank = "scontrino e banca"
    override fun receiptOf(i: Int, n: Int) = "Scontrino $i di $n"
    override fun fromChatelaineMoreWaiting(n: Int) = when (n) {
        0 -> fromChatelaine
        1 -> "Da Chatelaine · ancora 1 in attesa"
        else -> "Da Chatelaine · altri $n in attesa"
    }
    override fun linesFrom(lines: Int, categories: Int) =
        "${n(lines, "riga", "righe")} da ${n(categories, "categoria", "categorie")} di Chatelaine"
    override fun unlinkedNote(lines: Int) = "Nuova in Chatelaine, qui non c’è una categoria con questo nome. " +
        if (lines == 1) "La sua riga non ha ancora categoria." else "Le sue $lines righe non hanno ancora categoria."
    override fun unlinkedMovedNote(lines: Int) = "Nuova in Chatelaine, qui non c’è una categoria con questo nome. " +
        if (lines == 1) "La sua riga ha una categoria in questo scontrino; non viene collegato nulla."
        else "Le sue $lines righe hanno una categoria in questo scontrino; non viene collegato nulla."
    override fun needsCategory(names: List<String>) =
        "${joined(names, "e")} ${if (names.size == 1) "ha" else "hanno"} bisogno di una categoria prima di registrare."
    override fun record(total: String) = "Registra $total"
    override fun noCategoryYet(name: String) = "$name: ancora senza categoria"
    override fun closeReceiptBody(linesMoved: Int, source: String?, links: List<Pair<String, String>>, added: List<String>): String {
        val pieces = listOfNotNull(
            if (linesMoved == 1) "1 riga spostata in un’altra categoria" else if (linesMoved > 1) "$linesMoved righe spostate in un’altra categoria" else null,
            source?.let { "la fonte cambiata in $it" },
        ) + links.map { (c, t) -> "$c collegata a $t" } +
            listOfNotNull(if (added.isEmpty()) null else "${joined(added, "e")} ${if (added.size == 1) "aggiunta come categoria" else "aggiunte come categorie"}")
        val one = linesMoved + (if (source != null) 1 else 0) + links.size + added.size == 1
        return "${if (one) "La modifica andrà persa" else "Le modifiche andranno perse"}: ${pieces.joinToString(", ")}. Lo scontrino resta in attesa."
    }
    override val leaveForLater = "Lasciare questo scontrino per dopo?"
    override val laterAndLose = "Dopo, e perdi le modifiche"
    override fun lineLabel(name: String, pack: String?, quantity: Int) =
        (if (quantity > 1) "$quantity × " else "") + name + (pack?.let { ", $it" } ?: "")
    override fun namesDiffer(chatelaine: String, category: String) = "In Chatelaine si chiama $chatelaine; qui è collegata a $category."
    override fun renameInChatelaine(chatelaine: String, category: String) =
        "$chatelaine è collegata a $category. Rinominala $category in Chatelaine perché i nomi coincidano."
    override fun addedAsCategory(name: String) = "$name aggiunta come categoria."
    override val bankRowToPair = "Riga bancaria da abbinare"
    override fun nameAndDay(name: String, day: String) = "$name, $day"
    override fun fromTheBank(categories: List<String>) =
        "${categories.joinToString(", ")}, dalla banca · abbinare lo registra subito, come un solo pagamento"
    override fun pairsWithBankRow(text: String, day: String, amount: String) = "Si abbina alla riga bancaria $text ${del(day)}, $amount"
    override val fileTheDifference = "Archivia la differenza"
    override val moveALine = "Sposta una riga"
    override fun nowIn(category: String) = "ora in $category"
    override val inNoCategoryYet = "senza categoria"
    override fun movesKeepsLink(chatelaine: String) = "Sposta la riga solo in questo scontrino. $chatelaine di Chatelaine resta collegata come prima."
    override fun movesStaysUnlinked(chatelaine: String) = "Sposta la riga solo in questo scontrino. $chatelaine di Chatelaine resta senza collegamento."
    override fun linkNamed(name: String) = "Collega $name"
    override fun chatelaineCategoryWith(lines: Int) = "Di Chatelaine · ${n(lines, "riga", "righe")} in questo scontrino"
    override fun linkNote(name: String) =
        "$name di Chatelaine va nella categoria che scegli, in questo scontrino e nei prossimi. Puoi cambiarlo nelle impostazioni."
    override val addACategory = "Aggiungi una categoria"
    override val planPerMonth = "Piano al mese"
    override fun filedHere(name: String) = "$name di Chatelaine verrà archiviata qui, in questo scontrino e nei prossimi."

    override val suggestedReceipt = "Scontrino suggerito"
    override val pair = "Abbina"
    override val notThis = "Non questo"
    override val pairByHand = "Abbina a mano"
    override val fileUnder = "Archivia in…"
    override val thisStatement = "Questo estratto"
    override val toRecordTicked = "Da registrare, spuntate"
    override val moneyOut = "In uscita"
    override val moneyInToSavings = "In entrata, nei Risparmi"
    override val pairsWaiting = "Abbinamenti in attesa"
    override val recordedAlready = "Già registrate"
    override val statusPairSuggested = "Abbinamento suggerito"
    override val statusFileDifference = "Abbinamento: archivia la differenza per registrarlo"
    override val statusToRecord = "Da registrare"
    override val statusMoneyIn = "Entrata nei Risparmi, non reddito"
    override val statusRecordedAlready = "Già registrato: spunta solo per registrarlo di nuovo"
    override fun statementLine(file: String, range: String, rows: Int) = "$file · $range · ${n(rows, "riga", "righe")}"
    override val statusPaired = "Abbinato: registrato come un solo pagamento"
    override val statusRecurring = "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo"
    override val paired = "Abbinate"
    override val nothingToRecord = "Niente da registrare"
    override val noBankRowsFound = "Nessuna riga bancaria trovata"
    override val statementFormats = "Tesoriere legge estratti CSV con una colonna di data e una di importo, ed estratti OFX. Non è stato registrato nulla."
    override val pairGone = "Questo abbinamento non si può più registrare."
    override val noReceiptsToPair = "Nessuno scontrino da abbinare."
    override val waiting = "in attesa"
    override val recorded = "registrato"
    override val receipt = "Scontrino"
    override fun rowsNeedCategory(n: Int) =
        "${n(n, "riga", "righe")} ${if (n == 1) "ha" else "hanno"} bisogno di una categoria prima di registrare."
    override fun categoryDeletedSince(names: List<String>, amount: String) =
        if (names.size == 1) "${names.single()} è stata eliminata: scegli una categoria per i suoi $amount."
        else "${joined(names, "e")} sono state eliminate: scegli una categoria per i loro $amount."
    /** `dal 6 al 9 dicembre`, `dall’8 all’11 dicembre`, `dal 1° al 3 dicembre`. */
    override fun pairByHandNote(from: String, to: String, within: String) =
        "Prima gli scontrini ${if (elides(from)) "dall’$from" else "dal ${first(from)}"} ${if (elides(to)) "all’$to" else "al ${first(to)}"} " +
            "con un totale entro $within; si può scegliere qualsiasi scontrino."
    override fun pairWith(store: String, day: String) = "Abbina ${a(store)}, $day"
    override fun toPairWith(text: String, day: String) = "Da abbinare ${a(text)}, $day"
    override fun pairsWithReceipt(store: String, day: String, total: String) = "Si abbina allo scontrino $store ${del(day)}, $total"
    override fun difference(amount: String) = "Differenza $amount"
    override fun suggestionLine(categories: List<String>) =
        "${categories.joinToString(", ")} · abbinare lo registra subito, come un solo pagamento"
    override val suggestedLoggedPayment = "Pagamento suggerito, inserito da te"
    override fun loggedSuggestionLine(categories: List<String>) = "${categories.joinToString(", ")} · abbinarli ne fa un solo pagamento"
    override val loggedByYou = "Inseriti da te"
    override val receiptsSection = "Scontrini"
    override val nearDayFirst = "Prima quelli vicini al giorno della riga; se ne può scegliere uno qualsiasi."
    override val statusLeftUnticked = "Non spuntata"
    override val statusSetAside = "Esclusa"
    override val statusSetAsideBefore = "Esclusa in precedenza: spunta per registrarla"
    override val whyLeftOut = "Perché resta fuori?"
    override val setAsideExplain = "Una riga esclusa non sposta denaro. Il motivo viene conservato, e la riga torna esclusa in un estratto successivo."
    override val reasonOwnAccounts = "Tra i miei conti"
    override val reasonOwnAccountsSub = "Da o verso un altro tuo conto"
    override val reasonNotMine = "Non è mia"
    override val reasonNotMineSub = "Di un’altra persona, su un conto condiviso"
    override val reasonCounted = "Già contata"
    override val reasonCountedSub = "L’hai registrata in un altro modo"
    override val reasonOther = "Altro"
    override val reasonOtherSub = "Qualsiasi altra cosa, con una nota"
    override val note = "Nota"
    override val noBalance = "Questo file non dà saldi, quindi le righe non vengono controllate."
    override val balancesBreakHere = "Qui i saldi non tornano"
    override fun breakLine(file: String, rows: String, wentOut: String?, cameIn: String?) =
        "Dopo questa riga il file dice $file; le sue righe fanno $rows." + (wentOut?.let { " Sono usciti $it che il file non elenca." } ?: "") +
            (cameIn?.let { " Sono entrati $it che il file non elenca." } ?: "")
    override val addMissingRow = "Aggiungi la riga mancante"
    override val setAsideIncomplete = "Escludi come file incompleto"
    override fun breakNote(payee: String, amount: String) =
        "${a(payee).replaceFirstChar { it.uppercaseChar() }} i saldi non tornano per $amount: aggiungi la riga mancante o escludila prima."
    override fun missingHere(missing: String, left: String?, more: String?, moreOut: String?) = "$missing mancanti qui" +
        (left?.let { " · $it da aggiungere" } ?: "") + (more?.let { " · $it in più: aggiungi poi l’entrata" } ?: "") +
        (moreOut?.let { " · $it in più: aggiungi poi l’uscita" } ?: "")
    override fun addedLeft(added: String, left: String?, more: String?, moreOut: String?) = "$added aggiunti a mano" +
        (left?.let { " · $it da aggiungere" } ?: "") + (more?.let { " · $it in più di quanto manca: aggiungi il denaro entrato" } ?: "") +
        (moreOut?.let { " · $it in più di quanto manca: aggiungi il denaro uscito" } ?: "")
    override val addAnotherRow = "Aggiungi un’altra riga"
    override val leftToAdd = "Da aggiungere"
    override val moneyIn = "In entrata"
    override val differenceInFile = "Differenza nel file"
    override val addedByHand = "Aggiunte a mano"
    override val statusAddedByHand = "Aggiunta a mano"
    override val toRecordLower = "da registrare"
    override fun missingAside(amount: String, note: String) = "$amount mancanti qui, esclusi come file incompleto: $note"
    override fun whereBreaks(payee: String, day: String) = "Dove i saldi non tornano, ${a(payee)}, $day"
    override val day = "Giorno"
    override val fileUnderTitle = "Archivia in"
    override val addedNote = "Segnata come aggiunta a mano. Quando la sua riga bancaria arriva in un estratto successivo, viene proposta come abbinamento."
    override val addThisRow = "Aggiungi questa riga"
    override val fileIncomplete = "File incompleto"
    override fun missingAt(amount: String, payee: String, day: String) = "$amount mancanti ${a(payee)}, $day"
    override fun incompleteExplain(amount: String) = "I $amount restano con questo estratto come mancanti dal file. Non spostano denaro."
    override val whichAccount = "Di quale conto bancario è?"
    override val whichAccountExplain = "Il file dà i saldi ma nessun numero di conto. I file con le stesse colonne verranno abbinati alla tua risposta."
    override fun lastStatement(day: String, amount: String) = "Ultimo estratto al $day, $amount"
    override val newBankAccount = "Nuovo conto bancario"
    override val newAccountExplain = "Si vede solo in Tesoriere. Il saldo finale viene conservato per controllare il prossimo estratto."
    override val useThisName = "Usa questo nome"
    override val bankAccount = "Conto bancario:"
    override fun betweenNote(account: String, day: String, kept: String, start: String, less: String?, more: String?) =
        "L’ultimo estratto di $account finiva il $day a $kept; questo parte da $start" +
            (more?.let { ", $it in più. Il denaro entrato tra i due estratti può spiegarlo." }
                ?: ((less?.let { ", $it in meno" } ?: "") + ". I pagamenti inseriti a mano possono spiegarlo."))
    override val dismiss = "Ignora"
    override val moveIntoGoalSection = "Oppure spostalo in un obiettivo, da spendere poi"
    override fun goalHeld(amount: String) = "$amount messi da parte"
    override val countsInNoSpending = "non contano nella spesa ora"
    override fun intoGoal(goal: String) = "In $goal, da spendere poi"
    override val movedIntoGoals = "Di cui spostati negli obiettivi"
    override val closeThisStatement = "Chiudere questo estratto?"
    override fun closeStatementBody(added: Int, notes: Int, account: String?, incomplete: String?): String {
        // "conto bancario aggiunto: <nome>" agrees with a name of either gender, and comes last so its colon ends the list
        val pieces = listOfNotNull(
            "${n(added, "riga aggiunta", "righe aggiunte")} a mano".takeIf { added > 0 },
            "${n(notes, "riga esclusa", "righe escluse")} con una nota".takeIf { notes > 0 },
            incomplete?.let { "$it esclusi come file incompleto" },
            account?.let { "conto bancario aggiunto: $it" },
        )
        val one = added + notes + (if (account != null) 1 else 0) + (if (incomplete != null) 1 else 0) == 1
        return "${if (one) "La modifica andrà persa" else "Le modifiche andranno perse"}: ${pieces.joinToString(", ")}."
    }
    override fun otherNote(note: String) = "Altro: $note"
    override val remove = "Rimuovi"
    override val moneySetAside = "Escluse"
    override val setAsideBefore = "Escluse in precedenza"
    override fun setAsideAmount(amount: String) = "Escludi $amount"
    override fun rowsNeedReason(n: Int) =
        "${n(n, "riga non spuntata", "righe non spuntate")} ${if (n == 1) "ha" else "hanno"} bisogno di un motivo prima di registrare."
    override fun recordRows(n: Int, out: String?, inn: String?, aside: String?) =
        "Registra ${n(n, "riga", "righe")}: " + listOfNotNull(out?.let { "$it escono" }, inn?.let { "$it entrano" }, aside?.let { "$it esclusi" }).joinToString(", ")
    override fun statementStrip(ticked: Int, pairs: Int, recorded: Int, unticked: Int, aside: Int, asideMoney: String?, asideBefore: Int) = listOfNotNull(
        n(ticked, "spuntata", "spuntate").takeIf { ticked > 0 },
        "${n(pairs, "abbinamento", "abbinamenti")} in attesa".takeIf { pairs > 0 },
        n(unticked, "non spuntata", "non spuntate").takeIf { unticked > 0 },
        n(aside, "esclusa", "escluse").takeIf { aside > 0 },
        asideMoney?.let { "$it esclusi" },
        n(asideBefore, "esclusa in precedenza", "escluse in precedenza").takeIf { asideBefore > 0 },
        n(recorded, "già registrata", "già registrate").takeIf { recorded > 0 },
    ).joinToString(" · ")

    override val newPayment = "Nuovo pagamento"
    override val editThePayment = "Modifica il pagamento"
    override val payment = "Pagamento"
    override val amount = "Importo"
    override val category = "Categoria"
    override val splitAcrossCategories = "Dividi tra più categorie"
    override val spentWithThisPayment = "Speso, con questo pagamento"
    override val splitThePayment = "Dividi il pagamento"
    override val parts = "Parti"
    override val leftToFile = "Da archiviare"
    override val uncategorised = "Senza categoria"
    override val addAPart = "Aggiungi una parte"
    override val date = "Data"
    override val payee = "Beneficiario"
    override val bankRow = "Riga bancaria"
    override val noneEnteredByHand = "nessuna, inserito a mano"
    override val split = "Dividi"
    override val edit = "Modifica"
    override val search = "Cerca"
    override val movedFromSavings = "Spostati dai Risparmi"
    override fun inAll(total: String) = "$total in tutto"
    override fun savePayment(amount: String) = "Salva pagamento, $amount"
    override fun splitNote(remainder: String) = "$remainder non sono ancora in una categoria. Assegnali a una parte per salvare."
    override fun splitStrip(inCategories: String, left: String) = "$inCategories in categorie · $left da archiviare"
    override val saveFailed = "Non è stato possibile salvare. Non è stato registrato nulla. Riprova."
    override fun loggedByHandInto(month: String) = "Inserito a mano, ${a(month)}"
    override fun categoryWithPayment(category: String, spent: String, plan: String) =
        "$category questo mese, con questo pagamento: $spent di $plan"
    override fun categoryThisMonth(category: String) = "$category questo mese"
    override fun today(day: String) = "Oggi, $day"
    override fun toGoal(name: String) = "All’obiettivo: $name"
    override val incomeSalaryByHand = "Entrata: stipendio, inserita a mano"
    override val fromSavingsSource = "dai Risparmi"
    override fun categoryList(names: List<String>, difference: Boolean) = (names + listOfNotNull("differenza".takeIf { difference })).joinToString(", ")

    override val newCategory = "Nuova categoria"
    override val usedBefore = "Già usati"
    override val whoWasPaid = "Chi è stato pagato"
    override val changeThePayment = "Modifica il pagamento"
    override val weekdayInitials = listOf("L", "M", "M", "G", "V", "S", "D")
    override fun partOf(payee: String, amount: String) = "Parte di $payee, $amount"
    override fun spentThisMonth(spent: String, plan: String) = "$spent di $plan questo mese"
    override fun comesFrom(amount: String) = "Da dove vengono i $amount"
    override fun goalSaved(amount: String) = "$amount messi da parte"
    override fun nowOn(day: String) = "ora $day"
    override fun useTyped(text: String) = "Usa “$text”"
    override fun lastOn(day: String) = "l’ultimo ${il(day)}"
    override fun goalHolds(goal: String, amount: String) = "$goal contiene $amount"
    override fun goalShortBody(rest: String) = "Questo pagamento lo prende tutto, e gli altri $rest vengono dai Risparmi."
    override fun takeFromSavings(rest: String) = "Prendi $rest dai Risparmi"

    override val categories = "Categorie"
    override val goals = "Obiettivi"
    override val recurringExpenses = "Spese ricorrenti"
    override val add = "Aggiungi"
    override val perMonth = "/mese"
    override fun monthlyUntil(amount: String, month: String) = "$amount al mese, fino ${a(month)}"
    override fun startMonth(month: String) = "Inizia $month"
    override fun startMonthAsk(month: String) = "Iniziare $month?"
    override fun newMonthBody(left: String, month: String, zero: String, due: List<String>) =
        "${left.replaceFirstChar { it.uppercase() }} resta com’è. ${month.replaceFirstChar { it.uppercase() }} inizia con ogni categoria a $zero spesi e gli stessi piani" +
            when (due.size) {
                0 -> "."
                1 -> "; ${due[0]}, scade il 1° $month."
                else -> "; ${due.dropLast(1).joinToString("; ")}, e ${due.last()}, scadono il 1° $month."
            }
    override val notYet = "Non ancora"

    override val coverage = "Copertura"
    override val ofSavingsAtRecentSpending = "di Risparmi alla spesa recente"
    override val coverageNotYet = "compare quando c’è una spesa con cui confrontare i Risparmi"
    override val ageOfMoney = "Età del denaro"
    override val incomeAndExpenses = "Entrate e uscite"
    override val changeMonth = "Cambia mese"
    override val monthTitle = "Mese"
    override val forTheReports = "Per i resoconti"
    override fun amountSpent(amount: String) = "$amount spesi"
    override fun spendingIn(month: String) = "Spese di $month"
    override fun monthSoFar(month: String) = "$month, finora"
    override fun days(n: Int) = n(n, "giorno", "giorni")
    override fun ageOfMoneyLine(threeMonthsAgo: Int?) = "giorni prima che un euro venga speso" +
        (threeMonthsAgo?.let { "; $it tre mesi fa" } ?: "")

    override val lookAndLanguage = "Aspetto e lingua"
    override val theme = "Tema"
    override val accent = "Colore"
    override val steel = "Acciaio"
    override val mauve = "Malva"
    override val language = "Lingua"
    override val asTheDevice = "Come il dispositivo"
    override val themePickerLine = "Chiaro o scuro"
    override val light = "Chiaro"
    override val dark = "Scuro"
    override val chatelaineReceipts = "Scontrini di Chatelaine"
    override val receiptFolder = "Cartella scontrini"
    override val pickUpReceipts = "Raccogli scontrini"
    override val whenTheAppOpens = "All’apertura dell’app"
    override val categoryLinks = "Collegamenti categorie"
    override val categoryLinksHeader = "Collegamenti: Chatelaine → Tesoriere"
    override val linksNote = "Una modifica vale per i prossimi scontrini; quelli già registrati restano com’erano."
    override val yourData = "I tuoi dati"
    override val backupAndCopies = "Backup e copie automatiche"
    override val appLock = "Blocco app"
    override val profiles = "Profili"
    override val trash = "Cestino"
    override val scienceTopics = "Argomenti scientifici"
    override val off = "No"
    override fun items(n: Int) = n(n, "elemento", "elementi")
    override fun linked(n: Int) = n(n, "collegata", "collegate")
    override fun weeklyLastOn(day: String) = "Settimanale, l’ultimo ${il(day)}"
    override fun languageValue(device: Lang) = "${if (device == Lang.IT) "Italiano" else "Inglese"}, come il dispositivo"
    override fun languageLine(device: Lang) = "Lingua: ${languageValue(device).replaceFirstChar { it.lowercaseChar() }}"

    override val startEmpty = "Inizia da zero"
    override val startEmptyLine = "Imposta a mano Risparmi e categorie."
    override val importSciFin = "Importa un backup di Sci-Fin"
    override val importSciFinLine = "Porta registro, categorie, obiettivi e impostazioni."
    override val tagline = "Risparmi, categorie e gli scontrini che manda Chatelaine, tenuti su questo dispositivo."
    override val change = "Cambia"
    override val languagePicked = "Lingua: italiano"
    override val languagePickerLine = "Le parole dell’app; ciò che hai scritto resta com’è"
    override fun asTheDeviceIs(device: Lang) = "Come il dispositivo: ${if (device == Lang.IT) "italiano" else "inglese"}"
    override val english = "English"
    override val italiano = "Italiano"
    override val firstProfileName = "Principale"

    override val accounts = "Conti"
    override val ledgerRows = "Righe del registro"
    override val categoryForEachExpense = "Una categoria per ogni spesa ricorrente"
    override val sciFinKeptNone = "Sci-Fin non le teneva. I pagamenti di ognuna vanno da ora nella categoria che le dai."
    override val pickOrCreate = "Scegli o crea una categoria"
    override val categoryForEachCard = "Una categoria per i pagamenti di ogni carta"
    override val passwordOfBackup = "Password del backup"
    override val wrongPassword = "Questa password non apre il file. Non è stato importato nulla. Riprova."
    override val openTheBackup = "Apri il backup"
    override val theBackup = "Il backup"
    override val exported = "Esportato"
    override val encrypted = "Cifrato"
    override val yesWithPassword = "sì, con una password"
    override val eachArrivesNew = "Ogni Profilo di Sci-Fin nel file arriva qui come nuovo Profilo; non viene unito nulla a questo."
    override val pickAnotherFile = "Scegli un altro file"
    override val newerSciFin = "Questo backup viene da un Sci-Fin più recente"
    override val notABackup = "Questo non è un backup di Sci-Fin"
    override val notABackupLine = "Tesoriere non riesce a leggerlo come file di backup. Non è stato importato nulla."
    override val otherApp = "Questo backup viene da un’altra app"
    override val otherAppLine = "Non è stato creato da Sci-Fin. Non è stato importato nulla."
    override val newerFormat = "Questo backup è cifrato in un modo più recente"
    override val newerFormatLine = "La sua cifratura è più recente di quella che questo Tesoriere sa aprire. Non è stato importato nulla."
    override val damaged = "Questo backup è danneggiato"
    override val damagedLine = "Una parte non si legge, quindi non è stato importato nulla. Esporta un nuovo backup da Sci-Fin."
    override val name = "Nome"
    override val notSetYet = "Non ancora impostati"
    override val setSavings = "Imposta i Risparmi"
    override fun setSavingsTo(amount: String) = "Imposta i Risparmi, $amount"
    override val setSavingsNote = "I soldi che hai e che non hai messo da parte in un obiettivo. Se li cambi dopo, la modifica resta scritta nel registro."
    override val noCategoriesYet = "Ancora nessuna categoria: aggiungile in Piano."
    override fun spentIn(month: String, amount: String) = "Speso ${a(month)}: $amount"
    override val save = "Salva"
    override fun saveNamed(name: String) = "Salva $name"
    override val goal = "Obiettivo"
    override val moneySetAsideOutOfSavings = "Soldi presi dai Risparmi e messi da parte"
    override val target = "Importo da raggiungere"
    override val savedSoFar = "Messi da parte finora"
    override val planItBy = "Pianifica in base a"
    override val aDate = "Una data"
    override val aMonthlyAmount = "Un importo al mese"
    override val by = "Entro"
    override val eachMonth = "Ogni mese"
    override fun aMonth(amount: String) = "$amount al mese"
    override fun goalNote(plan: String?) = (plan?.let { "$it. " } ?: "") +
        "Se cambi quanto hai messo da parte finora, la differenza esce dai Risparmi o ci torna."
    override val noTargetNote = "Senza un importo da raggiungere, l’obiettivo non ha una data né un importo al mese."
    override val savedComesOutOfSavings = "Quanto hai messo da parte finora esce dai Risparmi."
    override val recurringExpense = "Spesa ricorrente"
    override val knownInAdvance = "Un costo noto in anticipo"
    override val amountEachTime = "Importo, ogni volta"
    override val every = "Ogni"
    override val nextDue = "Prossima scadenza"
    override val firstDay = "Primo giorno"
    override val secondDay = "Secondo giorno"
    override fun dayNumber(n: Int) = "Giorno $n"
    override fun setsAside(share: String, category: String) = "Mette da parte $share al mese in $category fino alla scadenza."
    override fun dueThen(next: String, then: String) = "Scade ${il(next)}, poi ${il(then)}."
    override fun twiceAMonthNote(total: String, next: String, then: String) = "$total al mese. ${dueThen(next, then)}"
    override fun cadenceOption(c: CadenceChoice) = when (c) {
        CadenceChoice.WEEK -> "Ogni settimana"
        CadenceChoice.TWO_WEEKS -> "Ogni 2 settimane"
        CadenceChoice.TWO_DAYS -> "Due volte al mese, in due giorni che scegli"
        CadenceChoice.MONTH -> "Ogni mese, alla stessa data"
        CadenceChoice.DAYS_30 -> "Ogni 30 giorni"
        CadenceChoice.TWO_MONTHS -> "Ogni 2 mesi, alla stessa data"
        CadenceChoice.DAYS_60 -> "Ogni 60 giorni"
        CadenceChoice.YEAR -> "Ogni anno, alla stessa data"
        CadenceChoice.DAYS_365 -> "Ogni 365 giorni"
    }
    override fun cadenceValue(c: CadenceChoice) =
        if (c == CadenceChoice.TWO_DAYS) "Mese, in due giorni che scegli" else cadenceOption(c).removePrefix("Ogni ").replaceFirstChar { it.uppercase() }
    override fun howOften(name: String) = "Ogni quanto scade $name"
    override fun ofEveryMonthFor(name: String) = "Di ogni mese, per $name"
    override fun tapADay(taken: Int, takenIsFirst: Boolean) =
        "Tocca un giorno per sceglierlo. Il giorno $taken è già il ${if (takenIsFirst) "primo" else "secondo"}."
    override val shortMonthNote = "Nei mesi senza questo giorno vale l’ultimo del mese."
    override fun dueLine(c: CadenceChoice, day: String, share: String?, days: Pair<Int, Int>?): String {
        val how = when (c) {
            CadenceChoice.WEEK -> "settimanale"
            CadenceChoice.TWO_WEEKS -> "ogni 2 settimane"
            CadenceChoice.TWO_DAYS -> days?.let { (a, b) -> "${il("$a")} e ${il("$b")}" } ?: "due volte al mese"
            CadenceChoice.MONTH -> "mensile"
            CadenceChoice.DAYS_30 -> "ogni 30 giorni"
            CadenceChoice.TWO_MONTHS -> "ogni 2 mesi"
            CadenceChoice.DAYS_60 -> "ogni 60 giorni"
            CadenceChoice.YEAR -> "annuale"
            CadenceChoice.DAYS_365 -> "ogni 365 giorni"
        }
        // a weekday stands with no article: `scade venerdì 18 dicembre`
        val due = if (day.first().isDigit()) il(day) else day
        return "scade $due · $how" + (share?.let { ", $it al mese" } ?: "")
    }

    override fun moveToTrashAsk(name: String) = "Spostare $name nel Cestino?"
    override fun goalTrashBody(amount: String) =
        "Contiene $amount. Riportali nei Risparmi, altrimenti vanno nel Cestino con l’obiettivo e non contano più. Il Cestino lo tiene per 30 giorni."
    override fun moveAndReturn(amount: String) = "Sposta e riporta $amount"
    override fun moveWithIts(amount: String) = "Sposta con i suoi $amount"
    override fun keepItem(name: String) = "Tieni $name"
    override fun linkedTrash(name: String, owed: String?, loan: Boolean, alone: Boolean) =
        "Con la spesa va nel Cestino anche ${if (loan) "il prestito" else "la carta"} $name${owed?.let { ", con $it ancora da pagare" } ?: ""}." +
            if (alone) " Il Cestino tiene tutto per 30 giorni." else ""
    override val goalGone = "L’obiettivo da cui veniva è stato eliminato"
    override val accountGone = "Il conto a cui era addebitato è stato eliminato"
    override fun savingsInstead(amount: String, back: Boolean) = if (back) "$amount tornano invece nei Risparmi." else "$amount escono invece dai Risparmi."
    override val accountGoneBody = "Non è più nell’app, quindi il suo saldo non cambia."
    override val keepThePayment = "Tieni il pagamento"
    override fun recurringTrashBody(amount: String, day: String, negative: String, category: String, month: String) =
        "Per ${il(day)} sono stati messi da parte $amount. Se li riporti nei Risparmi, contano come $negative in $category ${a(month)}. " +
            "Altrimenti restano contati come spesi. Il Cestino tiene la spesa per 30 giorni."
    override fun moveLeaveSpent(amount: String) = "Sposta e lascia $amount come spesi"
    override val anotherCategory = "Un’altra categoria"
    override fun beforeTrash(category: String, item: String?) =
        if (item == null) "Prima di spostare $category nel Cestino" else "Per $item, prima di spostare $category nel Cestino"
    override fun onlyCategory(category: String) = "$category è l’unica categoria presente ed è in uso. Prima di poterla eliminare devi almeno aggiungerne un’altra, da Piano."
    override fun partsNotTheAmount(parts: String, amount: String) = "La somma fa $parts, non $amount. Correggi le sue parti per salvare."
    override val pickACategoryToSave = "Scegli una categoria per salvare."
    override fun categoryTrashNote(category: String, item: String?, monthly: String?) =
        (if (item != null && monthly != null) "$item, $monthly al mese, va da ora in poi nella categoria che scegli."
        else "Da ora in poi tutto quello che va in $category passa alla categoria che scegli.") +
            " Quanto hai già speso resta in $category. Il Cestino tiene $category per 30 giorni."
    override fun moveNamedToTrash(name: String) = "Sposta $name nel Cestino"
    override fun spentOfIn(spent: String, plan: String, month: String) = "$spent di $plan ${a(month)}"

    override val changeSavings = "Modifica i Risparmi"
    override fun savingsNow(amount: String) = "Ora $amount"
    override fun savingsCorrection(signed: String) =
        "I soldi che hai e che non hai messo da parte in un obiettivo. Aggiunge al registro una correzione di $signed."
    override val closeWithoutSaving = "Chiudere senza salvare?"
    override val notSavedYet = "Quello che hai modificato qui non è ancora salvato."
    override val keepEditing = "Continua a modificare"
    override fun changeMonthToo(month: String) = "Cambiare anche $month?"
    override fun monthDifference(month: String, name: String, amount: String, more: Boolean, days: List<String>) =
        "${month.replaceFirstChar { it.uppercase() }} è già contato con i dati di prima. Con quelli nuovi, $name prende $amount in ${if (more) "più" else "meno"} dai Risparmi, ${joined(days.map(::il), "e")}."
    override fun returnToSavings(amount: String) = "Riporta $amount nei Risparmi"
    override fun leaveAsItIs(month: String) = "Lascia $month com’è"

    override fun bankRowLine(text: String, day: String) = "$text, $day"
    override val notMatchedYet = "non ancora abbinata"
    override fun removeNote(missing: String) = "Rimuovi la nota, mancano $missing"
    override fun removeAdded(amount: String) = "Rimuovi la riga aggiunta, $amount"

    override val movedTitle = "Il file dei dati era danneggiato"
    override fun movedBody(file: String) =
        "Tesoriere l’ha messo da parte come $file ed è partito con un file vuoto. Non è stato cancellato nulla. Ripristina il tuo ultimo backup per riavere i dati."
    override val notMovedTitle = "Il file dei dati è danneggiato"
    override val notMovedBody = "Tesoriere non è riuscito a metterlo da parte, quindi non l’ha aperto. Non è stato cancellato nulla. Libera spazio sul dispositivo o sposta tu il file, poi riapri Tesoriere."
    override val noSpaceTitle = "Spazio libero insufficiente"
    override val noSpaceBody = "Prima di questo aggiornamento Tesoriere tiene una copia dei tuoi dati, e non c’è spazio. I tuoi dati sono com’erano. Libera un po’ di spazio, poi riprova."
    override val newerTitle = "I tuoi dati vengono da un Tesoriere più recente"
    override fun newerBody(theirs: Int, ours: Int) =
        "Sono stati salvati da una versione che scrive lo schema $theirs; questa legge fino allo schema $ours. Non è stato cambiato nulla. Installa il Tesoriere più recente."
    override val updateFailedTitle = "L’aggiornamento dei dati non è finito"
    override val updateFailedBody = "I tuoi dati sono come prima, e una copia è tenuta accanto. Tesoriere riproverà alla prossima apertura."
    override val notReadTitle = "Tesoriere non è riuscito a leggere i dati"
    override val notReadBody = "Il file è al suo posto e non è stato cambiato nulla. Riavvia il dispositivo, poi riapri Tesoriere."
    override val busyTitle = "Tesoriere è già aperto"
    override val busyBody = "Un’altra finestra di Tesoriere sta usando i tuoi dati. Chiudila prima, poi apri Tesoriere qui."
    override val unreadableTitle = "Un file dei dati era danneggiato"
    override val unreadableBody = "Tesoriere ha conservato il file danneggiato e non ha cancellato nulla, ma la nota che indicava quale file e in che data non si legge più. Se le cifre non sono quelle che ti aspetti, ripristina il tuo ultimo backup."
    override val tryAgain = "Riprova"
    override val carryOn = "Continua"

    override val spent = "Speso"
    override fun inMonth(month: String) = a(month).replaceFirstChar { it.uppercase() }
    override val moveToTrash = "Sposta nel Cestino"
    override val payeeCategoryOrAmount = "Beneficiario, categoria o importo"
    override fun foundInEveryMonth(n: Int) = "$n ${if (n == 1) "trovato" else "trovati"}, in tutti i mesi"
    override fun stored(label: String) = when (label) {
        StoredLabels.CORRECTION -> "Correzione"
        StoredLabels.STARTING_BALANCE -> "Saldo iniziale"
        StoredLabels.AUTO_DEPOSIT -> "Deposito automatico"
        StoredLabels.PAYDAY -> "Giorno di paga"
        StoredLabels.SAVINGS -> "Risparmi"
        StoredLabels.GOAL_DELETED_RETURNED -> "Obiettivo eliminato — restituito ai Risparmi"
        StoredLabels.RECURRING_SWEEP -> "Accantonamento ricorrente"
        StoredLabels.DELETION_REVERSAL -> "Storno per eliminazione"
        StoredLabels.EDIT_RECONCILIATION -> "Riconciliazione per modifica"
        StoredLabels.ACCOUNT_CLOSED -> "Conto chiuso"
        StoredLabels.OPENING_BALANCE -> "Saldo di apertura"
        StoredLabels.PAID_OFF -> "Saldato"
        StoredLabels.INCREASED -> "Aumentato"
        StoredLabels.LOAN -> "Prestito"
        StoredLabels.LOAN_PAYMENT -> "Rata del prestito"
        StoredLabels.SAVINGS_GOAL -> "Obiettivo di risparmio"
        StoredLabels.LOAN_FINISHED -> "Prestito estinto"
        StoredLabels.DELETED_GOAL_PAYMENT -> "Pagamento da un obiettivo eliminato"
        StoredLabels.DELETED_ACCOUNT_PAYMENT -> "Pagamento a un conto eliminato"
        StoredLabels.RESTORED -> "Ripristinato dal Cestino"
        StoredLabels.STATEMENT_ENTRY -> "Voce dell’estratto"
        else -> StoredLabels.named(label)?.let { (template, name) ->
            when (template) {
                StoredLabels.TOWARD -> "Verso $name"
                StoredLabels.SPENT_FROM -> "Speso da $name"
                StoredLabels.PAYMENT_TO -> "Pagamento a $name"
                else -> "Pagamento $name"
            }
        } ?: label
    }
    override val writtenByTheApp = "scritto dall’app"
    override fun schemaLine(schema: Int, exportedDay: String?) = "Schema $schema" + (exportedDay?.let { " · esportato ${il(it)}" } ?: "")
    override fun dayAndYear(day: String, year: Int) = "${first(day)} $year"
    override fun arrivesAsNew(profile: String) = "Profilo “$profile”, arriva come nuovo Profilo"
    override fun cardPaidOff(card: String) =
        "Sci-Fin saldava $card senza categoria. I suoi pagamenti vanno nella categoria che le dai, così ciò che la carta ha pagato conta una volta sola."
    override fun needCategory(names: List<String>) =
        "${joined(names, "e")} ${if (names.size == 1) "ha" else "hanno"} bisogno di una categoria prima di importare."
    override fun importProfiles(n: Int) = "Importa ${n(n, "Profilo", "Profili")}"
    override fun newerSchemaLine(schema: Int, highest: Int) =
        "Il suo schema è $schema; Tesoriere legge i backup di Sci-Fin fino allo schema $highest. Non è stato importato nulla."
    override fun forItem(name: String) = "Per $name"
    override fun forAYear(name: String, amount: String) = "Per $name, $amount all’anno"
    override fun forAMonth(name: String, amount: String) = "Per $name, $amount al mese"
    override fun inProfile(profile: String) = "nel Profilo “$profile”"
    override fun createdInProfile(profile: String, plan: String) = "Viene creata nel Profilo “$profile” al suo arrivo, con un piano di $plan."
    override fun addNamed(name: String) = "Aggiungi $name"
}
