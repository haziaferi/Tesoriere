package com.hazia.tesoriere.statements

import com.hazia.tesoriere.engine.Accounts
import com.hazia.tesoriere.engine.Clock
import com.hazia.tesoriere.engine.Recurring
import com.hazia.tesoriere.engine.TransactionKey
import com.hazia.tesoriere.engine.Writes
import com.hazia.tesoriere.engine.minusDays
import com.hazia.tesoriere.engine.plusDays
import com.hazia.tesoriere.model.Money
import com.hazia.tesoriere.model.ProfileData
import com.hazia.tesoriere.model.StoredLabels
import com.hazia.tesoriere.pairing.Pairing
import com.hazia.tesoriere.payments.BankKeys
import com.hazia.tesoriere.payments.Part
import com.hazia.tesoriere.payments.Payment
import com.hazia.tesoriere.payments.PaymentDraft
import com.hazia.tesoriere.payments.PaymentNotice
import com.hazia.tesoriere.payments.PaymentSource
import com.hazia.tesoriere.payments.Payments
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/*
 * Ported from Sci-Fin native/shared/src/commonMain/kotlin/app/scifin/engine/Import.kt at 2892110.
 *
 * Statement import (SPEC R26, R103-R108): a CSV or OFX export is read on the device, each row is
 * annotated with what the Profile already knows, and the result is a review, never a write. One
 * confirm records the ticked rows, each with the statement's own day.
 *
 * Changed from Sci-Fin:
 * - amount() reads cents with whole-number arithmetic (SPEC R20, R104); Sci-Fin's went through a
 *   Double and rounded. A third decimal rounds the cent half up, as Sci-Fin's rounding did. A
 *   text holding `/`, `:` or a letter (other than a trailing DR or CR) is no amount, where
 *   Sci-Fin read a day's digits as one; the Unicode minus, the en dash and DR read as minus.
 * - The amount keyword "value" never takes a header holding "date" (SPEC R105): Sci-Fin let a
 *   Value date column become the amount of a Debit/Credit statement. Italian bank headers (Data
 *   contabile, Data valuta, Causale, Descrizione operazione, Dare, Avere, Addebiti, Accrediti and
 *   others) are keywords, and the booking date wins over the value date; Sci-Fin took the first.
 * - An outflow becomes a payment (SPEC R21) with the row's keys in its bankKeys: Sci-Fin's string
 *   target becomes a PaymentDraft with a source and parts. `cat:` is a draft from Savings,
 *   `spend:` a draft from a Goal, `charge:` a draft from an Account (SPEC R22, R54), and any of
 *   them may be split (SPEC R24). `payoff:` becomes [ReviewRow.payoffAccountId], written as
 *   Sci-Fin did through Accounts.quickAdd, but with R89's default, Savings, or nowhere for an
 *   Account linked to a recurring expense, and [ReviewRow.payoffFrom] to pick Savings, a Goal or
 *   nowhere per row (SPEC R89, R107); Sci-Fin always took it from Savings.
 * - Money in goes to Savings, and on into a Goal when [ReviewRow.incomingGoalId] names one, as
 *   Sci-Fin's `goal:<id>` target did: a `savings` row, then a goal quick-add of the same amount on
 *   the same day; a Goal deleted before Confirm leaves the money in Savings (SPEC R107). Money in
 *   can also be filed as a refund, a payment with a negative total and its keys (SPEC R21, R107),
 *   which Sci-Fin did not have.
 * - Keys are a BankKeys (SPEC R26), and duplicates are also found against every payment's
 *   bankKeys, so a bank row recorded through a pair is not offered again. The synthetic key makes
 *   the description's spacing one space and trims it first; Sci-Fin took it as written.
 * - A payee rule is learned from a row filed under one category, from any source; a split row
 *   teaches nothing (SPEC R108). Sci-Fin learned from a `cat:` target only. A rule pre-fills a
 *   one-part draft from Savings. Rules are kept under [payeeRuleName], the payee less words with a
 *   digit, masked card numbers and card-payment words, where Sci-Fin kept the whole payee; a rule
 *   kept under the whole payee still matches.
 * - canConfirm() replaces `unassigned()`: it also checks that a draft's parts add up (SPEC R23),
 *   and an outflow sent into a Goal holds it back, as Sci-Fin's `goal:` target on an outflow did.
 *   A row paid from a Goal short of it takes the rest from Savings, with the warning code of
 *   rowNotices() (SPEC R54, owner answer H of 2026-11-25, in place of answer 6 of 2026-11-24,
 *   which kept Confirm off).
 *   confirmSummary() gives the count and the money out and in apart, the figures of Sci-Fin's
 *   `importSummary()` line, as figures with no sentence (SPEC R16, R107).
 * - An outflow is RECURRING also when its amount is a recurring expense's amount, or what its rows
 *   dated on that due date hold, within [RECURRING_DAYS] of one of its due dates (SPEC R107);
 *   Sci-Fin matched the expense's name only. A card's payment is left out of both matches, the
 *   name match included, which Sci-Fin applied to every expense. Neither match finds a row dated
 *   before the later of the expense's first due date and its creation day (SPEC R60, owner
 *   ruling of 2026-11-25): Sci-Fin's name match had no date.
 * - No wording: Sci-Fin's review notes are dropped (the status is the code, SPEC R16), and its
 *   target lists with their labels (`inflowTargets`, `outflowTargets`) are the design pass's.
 * - Names: ImportRow is BankRow, ImportStatus is RowStatus (with PAIR, SPEC R37, R118),
 *   annotate() is review(), parseCSV/parseOFX are parseCsv/parseOfx.
 * - A row suggested as a receipt's pair (SPEC R118) arrives PAIR, unticked, naming the payment in
 *   [ReviewRow.pairPaymentId]; Confirm records nothing for a row that names a pair, which only
 *   Pairing.pairBankWithPayment records (SPEC R37, R119). Sci-Fin had no receipts.
 */

/** One parsed statement row. [amount] is signed: negative is money out. */
data class BankRow(val date: LocalDate, val amount: Money, val description: String, val fitid: String?)

/**
 * What the review thinks of a row (SPEC R107). PAIR: suggested as a receipt payment's pair, or a
 * payment logged by hand's (SPEC R37, R118, R153); SET_ASIDE: set aside by an earlier review (SPEC R154).
 */
enum class RowStatus { READY, INCOMING, DUPLICATE, RECURRING, PAIR, SET_ASIDE }
// PAIR on money in: the Savings row of money in added by hand at a break names it (SPEC R152, R153); [ReviewRow.pairPaymentId] holds that row's id

/**
 * A row in the review: what the app thinks, and what the user starts with. A ticked outflow is
 * recorded through [draft] (a payment, SPEC R21) or [payoffAccountId] (a payment off an Account,
 * SPEC R89), exactly one of them; both are null until the user files it or a payee rule
 * pre-fills a draft (SPEC R108). Money in goes to Savings, and on into the Goal [incomingGoalId]
 * when the user picks one, or, filed with a [draft] of negative total, is recorded as a refund
 * (SPEC R21, R107). [pairPaymentId] names the receipt payment the row is suggested as the pair of
 * (SPEC R118): while it is set, Confirm records nothing for the row, ticked or not; pairing records
 * it (Pairing.pairBankWithPayment), and the user turning the suggestion down sets it to null.
 */
data class ReviewRow(
    val row: BankRow,
    val keys: BankKeys,
    val payee: String,
    val status: RowStatus,
    val include: Boolean,
    val draft: PaymentDraft?,
    val payoffAccountId: String?,
    val pairPaymentId: String?,
    val incomingGoalId: String? = null,
    /**
     * Where a payoff of [payoffAccountId] takes its money from (SPEC R89, R107): Savings, a Goal or
     * nowhere; null takes R89's default, Savings unless the Account is linked to a recurring
     * expense; the user can set it per row.
     */
    val payoffFrom: Accounts.PayoffFrom? = null,
    /**
     * The category picked for a payoff of a Loan with nothing charged to it, which counts as
     * spending (SPEC R89, R107); null takes the Loan's linked payment's category.
     */
    val payoffCategoryId: String? = null,
    /**
     * The payments holding this row's keys (StatementImport.sameRow) when the review was built:
     * they stood for rows recorded before it, so none of them is a pair made since (SPEC R119).
     */
    val heldAtReview: Set<String> = emptySet(),
    /**
     * How many rows of this row's keys the import kept, when the review was built, that no payment
     * held: a payment deleted to the Trash leaves its row kept (SPEC R125). A payment that takes
     * the keys since, restored from the Trash say, stands for one of them and records no row.
     */
    val unheldAtReview: Int = 0,
    /**
     * Why the row is left unticked (SPEC R154): the reason the user gave, or, on a `SET_ASIDE` row,
     * the one an earlier review kept, which ticking it releases. Null while none is given.
     */
    val setAside: SetAside? = null,
    /**
     * A row the file lacks, added by hand at the break [addedAt] (SPEC R152), or, set aside as File
     * incomplete, the difference itself (SPEC R154): it holds no bank keys, and its payment is marked
     * as added by hand. Null for the file's own rows.
     */
    val addedAt: BreakId? = null,
    /**
     * On a row added by hand, the earliest day its bank row can be dated: the day of the row before
     * the break (SPEC R152). Its record keeps it, so that bank row is suggested as its pair (SPEC R153).
     */
    val addedFrom: LocalDate? = null,
    /**
     * The Goal a ticked outflow is moved into, as cash drawn to spend later from it (SPEC R107, R54):
     * its amount leaves Savings for the Goal as money put into a Goal does (SPEC R50), counting in no
     * spent, with its keys kept. Null for a row filed or paid off as any other.
     */
    val intoGoalId: String? = null,
)

/**
 * What the review's Confirm names (SPEC R107): how many ticked rows it records, and the money out,
 * the money in and the money set aside (SPEC R154) apart, each a positive figure. How it reads is
 * the design pass's (SPEC R16).
 */
data class ConfirmSummary(val count: Int, val moneyOut: Money, val moneyIn: Money, val moneySetAside: Money = 0, val movedIntoGoals: Money = 0)

object StatementImport {

    /** How many days either side of a due date a bank row of the expense's amount is its bill (SPEC R107). */
    const val RECURRING_DAYS = 3

    /**
     * A statement amount in cents (SPEC R104), with whole-number arithmetic only (SPEC R20). When
     * both separators appear the last is the decimal point; with one, three trailing digits mean a
     * thousands separator and any other count a decimal point. `(12,40)`, `12,40-`, `−12,40` and
     * `12,40 DR` are -12.40, `12,40 CR` is 12.40. A text holding `/`, `:` or any other letter is a
     * day, a time or a word, never an amount.
     */
    private val LEADING_CODE = Regex("""^[A-Za-z]{3}\s+(?=\S)""")
    private val TRAILING_CODE = Regex("""(?<=\S)\s+[A-Za-z]{3}$""")

    fun amount(raw: String?): Money? {
        if (raw == null) return null
        var s = raw.trim()
        // a trailing DR is money out, CR money in (SPEC R104)
        val suffix = s.takeLast(2).uppercase().takeIf { s.length > 2 && (it == "DR" || it == "CR") }
        if (suffix != null) s = s.dropLast(2).trim()
        // one three-letter currency code before or after the figure is ignored (SPEC R104)
        s = s.replaceFirst(LEADING_CODE, "").replaceFirst(TRAILING_CODE, "")
        if (s.any { it == '/' || it == ':' || it.isLetter() }) return null
        // the Unicode minus and the en dash stand for a minus
        var t = s.map { if (it == '−' || it == '–') '-' else it }.joinToString("").filter { it.isDigit() || it in ".,-+()" }
        if (t.isEmpty()) return null
        // one sign, at the start or the end: a minus inside, as in 12-03-2026, is no amount (SPEC R104, R106)
        val signs = t.count { it in "()-+" }
        val bracketed = t.startsWith("(") && t.endsWith(")")
        if (bracketed && signs != 2) return null
        if (!bracketed && (signs > 1 || (signs == 1 && t.first() !in "-+" && t.last() !in "-+"))) return null
        val neg = when (suffix) {
            "DR" -> true
            "CR" -> false
            else -> (t.startsWith("(") && t.endsWith(")")) || t.startsWith("-") || t.endsWith("-")
        }
        t = t.filter { it !in "()-+" }
        if (t.isEmpty()) return null
        val lastDot = t.lastIndexOf('.')
        val lastComma = t.lastIndexOf(',')
        val whole: String
        val fraction: String
        when {
            lastDot >= 0 && lastComma >= 0 -> {
                val dec = maxOf(lastDot, lastComma)
                val thousands = if (dec == lastComma) "." else ","
                whole = t.substring(0, dec).replace(thousands, "")
                fraction = t.substring(dec + 1)
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = maxOf(lastDot, lastComma)
                val tail = t.substring(sep + 1)
                if (tail.length == 3) { whole = t.replace(t[sep].toString(), ""); fraction = "" }
                else { whole = t.substring(0, sep); fraction = tail }
            }
            else -> { whole = t; fraction = "" }
        }
        if (whole.isEmpty() && fraction.isEmpty()) return null
        if (!whole.all { it in '0'..'9' } || !fraction.all { it in '0'..'9' }) return null
        val units = (whole.ifEmpty { "0" }).toLongOrNull() ?: return null
        if (units > Long.MAX_VALUE / 100 - 1) return null
        val hundredths = fraction.take(2).padEnd(2, '0').toLong()
        val roundUp = if (fraction.length > 2 && fraction[2] >= '5') 1 else 0
        val cents = units * 100 + hundredths + roundUp
        return if (neg) -cents else cents
    }

    /**
     * A statement day (SPEC R106): year first when it starts with four digits, else day first, so
     * 03/04/2026 is 3 April. A two-digit year is in the 2000s; a day that does not exist is null.
     */
    fun date(raw: String?): LocalDate? {
        val t = raw?.trim() ?: return null
        Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""").find(t)?.let { m ->
            return runCatching { LocalDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }
        Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})""").find(t)?.let { m ->
            val y = m.groupValues[3].let { if (it.length == 2) "20$it" else it }.toInt()
            return runCatching { LocalDate(y, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
        }
        return null
    }

    /** OFX (SPEC R103): each `<STMTTRN>` block is a row and carries its FITID. */
    fun parseOfx(text: String): List<BankRow> {
        val blocks = Regex("<STMTTRN>[\\s\\S]*?</STMTTRN>", RegexOption.IGNORE_CASE).findAll(text).map { it.value }
        fun field(b: String, tag: String) =
            Regex("<$tag>([^<\r\n]*)", RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)?.trim() ?: ""
        return blocks.mapNotNull { b ->
            val posted = field(b, "DTPOSTED").take(8)
            if (posted.length != 8) return@mapNotNull null
            val d = runCatching { LocalDate(posted.substring(0, 4).toInt(), posted.substring(4, 6).toInt(), posted.substring(6, 8).toInt()) }
                .getOrNull() ?: return@mapNotNull null
            val amt = amount(field(b, "TRNAMT"))?.takeIf { it != 0L } ?: return@mapNotNull null // a zero row moves nothing
            val name = field(b, "NAME").ifEmpty { field(b, "MEMO") }.ifEmpty { StoredLabels.STATEMENT_ENTRY }
            BankRow(d, amt, name, field(b, "FITID").ifEmpty { null })
        }.toList()
    }

    // booking dates first, value dates last (SPEC R105)
    private val VALUE_DATE_KEYS = listOf("value date", "data valuta")
    private val DATE_KEYS = listOf("data contabile", "data operazione", "booking date", "transaction date", "date", "data", "datum", "fecha") + VALUE_DATE_KEYS
    private val DESC_KEYS = listOf(
        "description", "descrizione operazione", "descrizione", "payee", "merchant", "details", "dettagli",
        "beschreibung", "verwendungszweck", "concepto", "narrative", "reference", "causale",
    )
    private val AMOUNT_KEYS = listOf("amount", "importo", "betrag", "value", "importe", "bedrag")
    private val DEBIT_KEYS = listOf("debit", "dare", "addebiti", "addebito", "uscite", "uscita", "soll", "withdrawal", "paid out")
    private val CREDIT_KEYS = listOf("credit", "avere", "accrediti", "accredito", "entrate", "entrata", "haben", "deposit", "paid in")

    /** The text's records: a newline ends one only outside quotes, so a quoted multi-line memo stays one field. */
    private fun csvRecords(text: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inQ = false
        for (ch in text) {
            when {
                ch == '"' -> { inQ = !inQ; cur.append(ch) }
                ch == '\n' && !inQ -> { out.add(cur.toString().removeSuffix("\r")); cur.setLength(0) }
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString().removeSuffix("\r"))
        return out.filter { it.isNotBlank() }
    }

    /** One record's fields; `""` inside quotes is one quote. */
    fun splitCsvLine(line: String, delim: Char): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inQ = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> if (inQ && i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ } else inQ = !inQ
                ch == delim && !inQ -> { out.add(cur.toString()); cur.setLength(0) }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out.map { it.trim() }
    }

    private fun words(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /**
     * The column for [keys], skipping columns another field already claimed (SPEC R105). Keys are
     * tried in their listed order, so "amount" beats "value"; a key matches a header that is the
     * key itself or the key plus one more word ("Booking date", "Amount EUR"), never a longer
     * phrase that merely holds it ("Credit card number"), and an exact header wins over that.
     */
    private fun find(header: List<String>, keys: List<String>, claimed: Set<Int>): Int {
        val free = header.indices.filter { it !in claimed }
        // the amount keyword "value" never takes "Value date", and a date keyword before the value
        // dates never takes a value-date column, so the booking date wins (SPEC R105)
        fun fits(k: String, i: Int) = when {
            k == "value" -> "date" !in words(header[i])
            k in DATE_KEYS && k !in VALUE_DATE_KEYS -> "value" !in header[i] && "valuta" !in header[i]
            else -> true
        }
        for (k in keys) free.firstOrNull { header[it].trim() == k }?.let { return it }
        for (k in keys) {
            val kw = words(k)
            free.firstOrNull { i ->
                val hw = words(header[i])
                fits(k, i) && hw.size <= kw.size + 1 && hw.windowed(kw.size).any { it == kw }
            }?.let { return it }
        }
        // a one-word compound still carries its key: German "Buchungsdatum", "Umsatzbetrag"
        for (k in keys) free.firstOrNull { i -> fits(k, i) && words(header[i]).let { it.size == 1 && ' ' !in k && it[0].contains(k) } }?.let { return it }
        return -1
    }

    /** CSV (SPEC R103, R105): no id, columns by header keyword, `;` where `,` is the decimal separator. */
    fun parseCsv(text: String): List<BankRow> = csvStatement(text).rows

    // a balance column's header words (SPEC R150), and the lines of an opening and a closing balance around the table
    private val BALANCE_KEYS = listOf("saldo", "balance", "running balance", "kontostand", "solde")
    private val OPENING_KEYS = listOf("saldo iniziale", "opening balance", "saldo di apertura", "anfangssaldo", "solde initial")
    private val CLOSING_KEYS = listOf("saldo finale", "closing balance", "saldo contabile finale", "endsaldo", "solde final")
    private val IBAN_LABEL = Regex("""\bIBAN\b[^A-Za-z0-9]*""", RegexOption.IGNORE_CASE)
    private val IBAN_START = Regex("""^[A-Z]{2}\d{2}[A-Z0-9]*$""")

    /**
     * The IBAN a line names after its `IBAN` label (SPEC R151), spaces left out, or null. It is read
     * in its own groups only: written whole, or in groups of up to four characters with single
     * spaces between, so a word after it (a currency, "Intestato a") is never taken in. Of the
     * readings, the longest that passes the IBAN check (ISO 13616, mod 97) is taken; with none that
     * passes, the groups up to the first word of letters alone.
     */
    internal fun iban(line: String): String? {
        val m = IBAN_LABEL.find(line) ?: return null
        // the IBAN ends where a character other than a letter, a digit or a space does: a field's delimiter, say
        val rest = line.substring(m.range.last + 1).takeWhile { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == ' ' }
        val tokens = rest.trim().split(Regex(" +")).map { it.uppercase() }
        val first = tokens.firstOrNull()?.takeIf { IBAN_START.matches(it) } ?: return null
        if (first.length > 4) return first.takeIf { it.length in 15..34 }
        val groups = mutableListOf(first)
        for (t in tokens.drop(1)) {
            if (t.length > 4 || !t.all { it in 'A'..'Z' || it in '0'..'9' } || groups.sumOf { it.length } + t.length > 34) break
            groups += t
        }
        val readings = (groups.size downTo 1).map { groups.take(it).joinToString("") }.filter { it.length in 15..34 }
        return readings.firstOrNull(::ibanChecks)
            ?: groups.filterIndexed { i, _ -> i == 0 || groups.subList(1, i + 1).none { g -> g.all { it in 'A'..'Z' } } }
                .joinToString("").takeIf { it.length in 15..34 }
    }

    /** The IBAN check (ISO 13616): its first four characters moved to the end, letters as 10 to 35, leave 1 when divided by 97. */
    private fun ibanChecks(s: String): Boolean {
        var rest = 0
        for (c in s.substring(4) + s.substring(0, 4)) {
            val v = if (c.isDigit()) c - '0' else c - 'A' + 10
            rest = if (v >= 10) (rest * 100 + v) % 97 else (rest * 10 + v) % 97
        }
        return rest == 1
    }

    /** The columns of one header line, or null when it names no day and no amount (SPEC R105). */
    private class Columns(val date: Int, val desc: Int, val debit: Int, val credit: Int, val amount: Int, val balance: Int)

    private fun columns(line: String, delim: Char): Columns? {
        val header = splitCsvLine(line, delim).map { it.lowercase() }
        val iDate = find(header, DATE_KEYS, emptySet())
        val iDesc = find(header, DESC_KEYS, setOf(iDate))
        // split columns first, so "Debit Amount" and "Credit Amount" are never taken as the signed amount
        val iDeb = find(header, DEBIT_KEYS, setOf(iDate, iDesc))
        val iCred = find(header, CREDIT_KEYS, setOf(iDate, iDesc, iDeb))
        val iAmt = find(header, AMOUNT_KEYS, setOf(iDate, iDesc, iDeb, iCred))
        if (iDate < 0 || (iAmt < 0 && iDeb < 0 && iCred < 0)) return null
        val iBal = find(header, BALANCE_KEYS, setOf(iDate, iDesc, iDeb, iCred, iAmt))
        return Columns(iDate, iDesc, iDeb, iCred, iAmt, iBal)
    }

    /** The amount a balance line gives: its last field that reads as one (SPEC R104). */
    private fun lineAmount(fields: List<String>): Money? = fields.asReversed().firstNotNullOfOrNull { amount(it.takeIf { f -> f.isNotBlank() }) }

    private fun startsWithAny(fields: List<String>, keys: List<String>): Boolean =
        fields.firstOrNull { it.isNotBlank() }?.lowercase()?.let { f -> keys.any { f.startsWith(it) } } == true

    /**
     * A CSV statement (SPEC R103, R105, R150, R151): its header is the first line that names a day
     * and an amount, so lines above it, an IBAN or an opening balance, are read for what they give;
     * a balance column gives each row's balance, and an opening and a closing balance line, above
     * or below the table, give the file's.
     */
    fun csvStatement(text: String): Statement {
        val lines = csvRecords(text)
        if (lines.isEmpty()) return Statement(emptyList())
        fun delimOf(l: String) = if (l.count { it == ';' } > l.count { it == ',' }) ';' else ','
        val at = lines.indices.firstOrNull { columns(lines[it], delimOf(lines[it])) != null } ?: return Statement(emptyList())
        val delim = delimOf(lines[at])
        val col = columns(lines[at], delim)!!
        val rows = ArrayList<BankRow>()
        val column = ArrayList<Money?>()
        var opening: Money? = null
        var closing: Money? = null
        var account: String? = null
        for ((i, line) in lines.withIndex()) {
            if (i == at) continue
            val c = splitCsvLine(line, delim)
            if (account == null && i < at) account = iban(line)
            if (startsWithAny(c, OPENING_KEYS)) { opening = lineAmount(c.drop(1)); continue }
            if (startsWithAny(c, CLOSING_KEYS)) { closing = lineAmount(c.drop(1)); continue }
            if (i < at) continue
            val d = date(c.getOrNull(col.date)) ?: continue
            var amt = if (col.amount >= 0) amount(c.getOrNull(col.amount)) else null
            if (amt == null && col.debit >= 0) amount(c.getOrNull(col.debit))?.takeIf { it != 0L }?.let { amt = -abs(it) }
            if (amt == null && col.credit >= 0) amount(c.getOrNull(col.credit))?.takeIf { it != 0L }?.let { amt = abs(it) }
            val a = amt ?: continue
            if (a == 0L) continue
            val desc = (if (col.desc >= 0) c.getOrNull(col.desc) else null)?.replace(Regex("\\s*\r?\n\\s*"), " ")
            rows += BankRow(d, a, desc?.ifEmpty { null } ?: StoredLabels.STATEMENT_ENTRY, null)
            column += if (col.balance >= 0) amount(c.getOrNull(col.balance)) else null
        }
        val balances = StatementBalances(opening, closing, null, column.takeIf { col.balance >= 0 })
        return Statement(rows, balances.takeIf { it.opening != null || it.closing != null || it.column != null }, account, lines[at].trim())
    }

    /** An OFX statement (SPEC R103, R150, R151): its rows, its `ACCTID`, and its `LEDGERBAL` with the day `DTASOF` gives. */
    fun ofxStatement(text: String): Statement {
        fun tag(b: String, t: String) = Regex("<$t>([^<\r\n]*)", RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)?.trim()?.ifEmpty { null }
        val ledger = Regex("<LEDGERBAL>[\\s\\S]*?(</LEDGERBAL>|(?=<AVAILBAL>)|$)", RegexOption.IGNORE_CASE).find(text)?.value
        val closing = ledger?.let { amount(tag(it, "BALAMT")) }
        val day = ledger?.let { tag(it, "DTASOF") }?.take(8)?.takeIf { it.length == 8 }?.let {
            runCatching { LocalDate(it.substring(0, 4).toInt(), it.substring(4, 6).toInt(), it.substring(6, 8).toInt()) }.getOrNull()
        }
        return Statement(parseOfx(text), closing?.let { StatementBalances(closing = it, closingDay = day) }, tag(text, "ACCTID"))
    }

    /** A statement of either format, OFX when the text holds `<OFX>` (SPEC R103). */
    fun statement(text: String): Statement =
        if (Regex("<OFX>", RegexOption.IGNORE_CASE).containsMatchIn(text)) ofxStatement(text) else csvStatement(text)

    /** Spaces, tabs, non-breaking and other Unicode spaces, in runs. */
    private val SPACING = Regex("[\\s\\u00A0\\u2007\\u202F]+")

    /** How many characters of a description a synthetic key keeps (SPEC R26). */
    const val KEY_TEXT = 40

    /** [s] with each run of spacing made one space, as a synthetic key takes a description (SPEC R26, R138). Ends are not trimmed. */
    internal fun spacedOnce(s: String): String = s.replace(SPACING, " ")

    /**
     * Both keys where the format allows (SPEC R26): the FITID is identity, the synthetic key catches a
     * CSV and an OFX of one period. The description's spacing is made one space and trimmed before
     * its first 40 characters are taken, so two exports that space one payee differently key alike;
     * a description with single spaces keys as it always did.
     */
    fun keys(r: BankRow): BankKeys {
        val desc = spacedOnce(r.description).trim()
        return BankKeys(r.fitid, "syn:${r.date}|${r.amount.toMajor2()}|${desc.take(KEY_TEXT).lowercase()}")
    }

    /** [k]'s two keys as strings (SPEC R26): `fit:<FITID>` when there is one, then the synthetic key. [withRow] keeps them. */
    fun keyStrings(k: BankKeys): List<String> = listOfNotNull(k.fitid?.let { "fit:$it" }, k.synKey)

    /** How a row with a FITID keeps its synthetic key, right after its FITID key: `f` before it, `fsyn:…`. */
    private const val FITID_SYN = "f"

    /**
     * Whether [a] and [b] key one bank row (SPEC R26, R119): by their FITIDs when both have one,
     * so two equal purchases of one day with FITIDs of their own are two rows; else by the synthetic key.
     */
    fun sameRow(a: BankKeys, b: BankKeys): Boolean = if (a.fitid != null && b.fitid != null) a.fitid == b.fitid else a.synKey == b.synKey

    /**
     * One recorded row as `ImportState.importedKeys` keeps it (SPEC R26): each recorded row appends
     * its FITID key, when it has one, then its synthetic key, marked `fsyn:` after a FITID key.
     * [synKey] is the plain `syn:` key, null for a FITID key kept alone.
     */
    internal data class KeptRow(val fitid: String?, val synKey: String?)

    /**
     * The recorded rows [d]'s import keeps, in the order they were recorded (SPEC R26). A FITID key
     * is followed by its own `fsyn:` key. Keys kept by the deduplicating code before every row kept
     * its own have a plain `syn:` key after a FITID key, which may be another row's: it is read as
     * the FITID's only when a payment holding that FITID holds that synthetic key, and else as a
     * row recorded with no FITID, the FITID key standing alone.
     */
    internal fun keptRows(d: ProfileData): List<KeptRow> = keptRows(d.importState.importedKeys, d.payments)

    /** The recorded rows of [kept] as [keptRows] reads them, [payments] telling an old list's FITID rows. */
    internal fun keptRows(kept: List<String>, payments: List<Payment>): List<KeptRow> = keptSpans(kept, payments).map { it.first }

    /** Each recorded row of [kept] with the entries that keep it, in order: the one reading of the list (SPEC R26). */
    private fun keptSpans(kept: List<String>, payments: List<Payment>): List<Pair<KeptRow, IntRange>> {
        val synOf = payments.mapNotNull { it.bankKeys }.filter { it.fitid != null }.groupBy({ it.fitid!! }, { it.synKey })
        val out = ArrayList<Pair<KeptRow, IntRange>>()
        var i = 0
        while (i < kept.size) {
            val k = kept[i]
            val next = kept.getOrNull(i + 1)
            when {
                k.startsWith("fit:") -> {
                    val fitid = k.removePrefix("fit:")
                    val syn = when {
                        next != null && next.startsWith(FITID_SYN + "syn:") -> next.removePrefix(FITID_SYN)
                        next != null && next.startsWith("syn:") && synOf[fitid]?.contains(next) == true -> next
                        else -> null
                    }
                    val width = if (syn != null) 2 else 1
                    out += KeptRow(fitid, syn) to (i until i + width)
                    i += width
                }
                // a marked key with no FITID key before it: a row recorded with a FITID, which is not known
                k.startsWith(FITID_SYN + "syn:") -> { out += KeptRow("", k.removePrefix(FITID_SYN)) to (i..i); i++ }
                else -> { out += KeptRow(null, k) to (i..i); i++ }
            }
        }
        return out
    }

    /** [kept] with one recorded row of keys [k] appended (SPEC R26): every recorded row is kept once, a FITID row's synthetic key marked. */
    internal fun withRow(kept: List<String>, k: BankKeys): List<String> =
        kept + listOfNotNull(k.fitid?.let { "fit:$it" }, if (k.fitid != null) FITID_SYN + k.synKey else k.synKey)

    /**
     * [kept] less one recorded row of keys [k], read as [keptRows] reads it with [payments] (SPEC
     * R26, R125, R128): the last row of its FITID, with the synthetic key kept with it; with no
     * FITID, the last row recorded with none carrying its synthetic key. Nothing when none is kept.
     */
    internal fun withoutRow(kept: List<String>, payments: List<Payment>, k: BankKeys): List<String> {
        val span = keptSpans(kept, payments).lastOrNull { (row, _) ->
            if (k.fitid != null) row.fitid == k.fitid else row.fitid == null && row.synKey == k.synKey
        }?.second ?: return kept
        return kept.filterIndexed { i, _ -> i !in span }
    }

    /** Whether a recorded row of FITID [fitid] is kept or held by a payment (SPEC R26). */
    private fun recordedByFitid(d: ProfileData, kept: List<KeptRow>, fitid: String): Boolean =
        kept.any { it.fitid == fitid } || d.payments.any { it.bankKeys?.fitid == fitid }

    /**
     * How many recorded rows carry synthetic key [syn] (SPEC R26): those the import keeps and those
     * payments hold, whichever are more, payments' keys being kept too; with [withoutFitid], only
     * rows recorded with no FITID, the ones a row with a FITID is compared with by that key.
     */
    private fun heldBySyn(d: ProfileData, kept: List<KeptRow>, syn: String, withoutFitid: Boolean): Int = maxOf(
        kept.count { it.synKey == syn && (!withoutFitid || it.fitid == null) },
        d.payments.count { p -> p.bankKeys?.let { it.synKey == syn && (!withoutFitid || it.fitid == null) } == true },
    )

    /**
     * Which rows of a statement are recorded already (SPEC R26, R107), indices into [rows]: a row
     * whose FITID was recorded; else, by synthetic key in the statement's order, as many rows as
     * recorded rows carry it, compared with the rows recorded with no FITID for a row with one,
     * the rows of the statement recorded by their FITID taking theirs.
     */
    internal fun recordedRows(d: ProfileData, rows: List<BankKeys>): Set<Int> {
        val kept = keptRows(d)
        val done = rows.indices.filterTo(HashSet()) { i -> rows[i].fitid?.let { recordedByFitid(d, kept, it) } == true }
        for ((syn, group) in rows.indices.filter { it !in done }.groupBy { rows[it].synKey }) {
            val withFit = group.filter { rows[it].fitid != null }
            val noFit = group.filter { rows[it].fitid == null }
            val byFit = withFit.take(heldBySyn(d, kept, syn, withoutFitid = true))
            done += byFit
            val taken = done.count { rows[it].synKey == syn }
            done += noFit.take(maxOf(0, heldBySyn(d, kept, syn, withoutFitid = false) - taken))
        }
        return done
    }

    /** How many rows recorded with no FITID carry synthetic key [syn]: the ones a row with a FITID is compared with (SPEC R26). */
    internal fun recordedWithoutFitid(d: ProfileData, syn: String): Int =
        heldBySyn(d, keptRows(d), syn, withoutFitid = true)

    /**
     * Whether [row] is recorded already (SPEC R26, R119), worked out as [recordedRows] works out the
     * review's statuses, over the rows of [review] (with [row] among them): its FITID recorded; or
     * every row of [review] it is counted with, of its synthetic key, with a FITID or without as it
     * is, and whose own FITID is not recorded, recorded by count. Two equal coffees of one day are
     * two rows, and one payment taking their key stands for one of them only. A row that arrived
     * `DUPLICATE` is recorded while the count still takes it.
     */
    fun rowRecorded(d: ProfileData, row: ReviewRow, review: List<ReviewRow>): Boolean {
        val at = review.indexOfFirst { it === row }.takeIf { it >= 0 } ?: review.indexOf(row)
        val rows = if (at >= 0) review else review + row
        val i = if (at >= 0) at else rows.lastIndex
        val keys = rows.map { it.keys }
        val kept = keptRows(d)
        val k = keys[i]
        if (k.fitid != null && recordedByFitid(d, kept, k.fitid)) return true
        val recorded = recordedRows(d, keys)
        if (rows[i].status == RowStatus.DUPLICATE) return i in recorded
        // the rows counted with it, as recordedRows groups them; recorded when no slot is left free
        val group = rows.indices.filter { j ->
            keys[j].synKey == k.synKey && (keys[j].fitid == null) == (k.fitid == null) &&
                keys[j].fitid?.let { recordedByFitid(d, kept, it) } != true
        }
        return group.all { it in recorded }
    }

    private fun Money.toMajor2(): String {
        val a = abs(this)
        return (if (this < 0) "-" else "") + "${a / 100}.${(a % 100).toString().padStart(2, '0')}"
    }

    /** A row's payee (SPEC R108): lower case, anything but letters, digits and spaces read as a space, runs of spaces made one. */
    fun normalisePayee(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** The bank's words for a card payment, dropped from a rule name (SPEC R108). Kept short on purpose. */
    private val PAYEE_NOISE = setOf("pos", "pagamento", "carta", "ore", "card", "payment")

    /**
     * The name a payee rule is kept under (SPEC R108): the payee less every word holding a digit
     * (dates, times, terminal ids, card numbers), every word of three or more x's (a masked card
     * number) and the card-payment words above; the whole payee when nothing is left.
     */
    fun payeeRuleName(description: String): String {
        val payee = normalisePayee(description)
        val kept = payee.split(' ').filter { w ->
            w.isNotEmpty() && w.none { it.isDigit() } && w !in PAYEE_NOISE && !(w.length >= 3 && w.all { it == 'x' })
        }
        return kept.joinToString(" ").ifEmpty { payee }
    }

    /**
     * The payment a [row] becomes: its day, minus its amount as the total, its description as the
     * payee. Money out is a purchase; money in a refund, with a negative total (SPEC R21, R107).
     * A row of zero moves nothing and becomes no payment: null.
     */
    fun draft(row: BankRow, parts: List<Part>, source: PaymentSource = PaymentSource.Savings): PaymentDraft? {
        if (row.amount == 0L) return null
        return PaymentDraft(row.date, -row.amount, source, row.description, parts)
    }

    /**
     * Annotates every row with what the Profile already knows (SPEC R107), newest first. Nothing
     * here writes. [today] is not read here; pairing (SPEC R37) uses it.
     */
    @Suppress("UNUSED_PARAMETER")
    fun review(d: ProfileData, rows: List<BankRow>, today: LocalDate): List<ReviewRow> {
        val rowKeys = rows.map(::keys)
        // twins told apart: FITIDs first, then as many rows of a synthetic key as were recorded (SPEC R26)
        val recorded = recordedRows(d, rowKeys)
        val kept = keptRows(d)
        /** The rows of [k]'s keys the import keeps and no payment holds: by FITID when it has one, else by synthetic key (SPEC R26, R125). */
        fun unheld(k: BankKeys): Int =
            if (k.fitid != null) maxOf(0, kept.count { it.fitid == k.fitid } - d.payments.count { it.bankKeys?.fitid == k.fitid })
            else maxOf(0, kept.count { it.synKey == k.synKey } - d.payments.count { it.bankKeys?.synKey == k.synKey })
        val holders = d.payments.filter { it.bankKeys != null }.groupBy { it.bankKeys!!.synKey }
        val byFitid = d.payments.filter { it.bankKeys?.fitid != null }.groupBy { it.bankKeys!!.fitid!! }
        /** The payments holding [k]'s row's keys now, before anything in this review is recorded. */
        fun heldBy(k: BankKeys): Set<String> =
            (holders[k.synKey].orEmpty() + k.fitid?.let { byFitid[it] }.orEmpty())
                .filterTo(HashSet()) { StatementImport.sameRow(it.bankKeys!!, k) }.mapTo(HashSet()) { it.id }
        // a card's payment is left out of both matches: its bank row is the payoff that lowers the card (SPEC R89, R93, R107)
        val byAmount = d.recurringExpenses.filter { !Recurring.paysCard(d, it) }
        val recurring = byAmount.map { it to words(normalisePayee(it.name)) }.filter { it.second.isNotEmpty() }
        /**
         * Whether an outflow [r] with payee words [pw] names a recurring expense (SPEC R107): whole
         * words either way round, "Rent" is in "Affitto casa rent", not in "Parent teacher assoc";
         * never for a row dated before its floor (Recurring.billFloor, SPEC R60, R61).
         */
        fun named(r: BankRow, pw: List<String>): Boolean = pw.isNotEmpty() && recurring.any { (e, nw) ->
            r.date >= Recurring.billFloor(d, e) &&
                (pw.windowed(nw.size).any { it == nw } || nw.windowed(pw.size).any { it == pw })
        }
        /**
         * Whether an outflow [r] is a recurring expense's bill by its amount and day (SPEC R107):
         * the days are its due dates on the chain (SPEC R61) and the days of its sweep rows, which
         * an edit of its schedule leaves where they were (SPEC R65); never for a row dated before
         * its floor (Recurring.billFloor).
         */
        fun billOf(r: BankRow): Boolean = byAmount.any { e ->
            if (r.date < Recurring.billFloor(d, e)) return@any false
            val from = r.date.minusDays(RECURRING_DAYS); val to = r.date.plusDays(RECURRING_DAYS)
            val rows = Recurring.dueDateRows(d, e)                                         // a share pays toward a bill still to come (SPEC R63)
            // what its rows dated a day hold: an edit with the difference declined leaves the old amount there
            fun held(day: LocalDate) = rows.filter { it.date == day }.sumOf { it.amount }.let { it > 0 && -r.amount == it }
            // on a due date the amount matches too; on a sweep row's day only what the rows hold,
            // so a share swept on the 1st does not make every bill of the full amount near a 1st its bill
            Recurring.dueDatesBetween(e, from, to).any { due -> -r.amount == e.amount || held(due) } ||
                rows.map { it.date }.filter { it >= from && it <= to }.distinct().any { held(it) }
        }
        val aside = setAsideRows(d, rowKeys, recorded)
        // money out not recorded yet nor set aside may be a receipt payment's pair (SPEC R118, R153)
        val pairs = Pairing.suggest(d, rows, rows.indices.filterTo(HashSet()) { i -> rows[i].amount < 0 && i !in recorded && i !in aside }) +
            // money in not recorded yet may be the bank row of money in added by hand at a break (SPEC R152, R153)
            Pairing.suggestAddedIn(d, rows, rows.indices.filterTo(HashSet()) { i -> rows[i].amount > 0 && i !in recorded && i !in aside })
        val built = rows.mapIndexed { i, r ->
            val keys = rowKeys[i]
            val payee = normalisePayee(r.description)
            val pw = words(payee)
            val status = when {
                i in recorded -> RowStatus.DUPLICATE
                // set aside by an earlier review: counted as recorded, and arriving set aside (SPEC R26, R154)
                i in aside -> RowStatus.SET_ASIDE
                r.amount > 0 -> if (i in pairs) RowStatus.PAIR else RowStatus.INCOMING
                i in pairs -> RowStatus.PAIR
                named(r, pw) -> RowStatus.RECURRING
                // a bank seldom writes the expense's name: its amount within 3 days of a due date finds it too
                billOf(r) -> RowStatus.RECURRING
                else -> RowStatus.READY
            }
            // a category is never guessed: only a rule the user taught pre-fills one, kept under the
            // row's rule name, else under its whole payee as a rule taught before rule names was (SPEC R108)
            val rule = if (r.amount < 0) {
                listOf(payeeRuleName(r.description), payee).firstNotNullOfOrNull { name ->
                    d.importState.payeeRules[name]?.takeIf { id -> d.categories.any { it.id == id } }
                }
            } else null
            ReviewRow(
                row = r, keys = keys, payee = payee, status = status,
                include = status == RowStatus.READY || status == RowStatus.INCOMING,
                draft = rule?.let { draft(r, listOf(Part(it, -r.amount))) },
                payoffAccountId = null, pairPaymentId = pairs[i], heldAtReview = heldBy(keys), unheldAtReview = unheld(keys),
                setAside = aside[i]?.let { SetAside(it.reason, it.note) },
            )
        }
        return reviewOrder(rows).map { built[it] }
    }

    /**
     * The order [review] gives the rows of a statement, as their places in [rows]: the newest day
     * first, one day's rows as the file lists them. A break's row ([BreakId.index]) is found in the
     * review through it.
     */
    fun reviewOrder(rows: List<BankRow>): List<Int> = rows.indices.sortedByDescending { rows[it].date }

    /**
     * The rows of a statement an earlier review set aside (SPEC R154, R26), indices into [rowKeys] to
     * what was kept: each kept row taken once, by [sameRow], in the statement's order, among the rows
     * not recorded already, so of two equal rows with one set aside the other arrives as new.
     */
    private fun setAsideRows(d: ProfileData, rowKeys: List<BankKeys>, recorded: Set<Int>): Map<Int, KeptSetAside> {
        val open = d.importState.setAside.filter { it.keys != null }.toMutableList()
        val out = HashMap<Int, KeptSetAside>()
        for (i in rowKeys.indices) {
            if (i in recorded) continue
            val e = open.firstOrNull { sameRow(it.keys!!, rowKeys[i]) } ?: continue
            open.remove(e)
            out[i] = e
        }
        return out
    }

    /** Whether row [r], left unticked, is set aside and so needs a reason (SPEC R107, R154): a row to record or of money in, a suggestion turned down, or one set aside before. */
    private fun asideable(r: ReviewRow): Boolean = !r.include && r.pairPaymentId == null &&
        r.status in setOf(RowStatus.READY, RowStatus.INCOMING, RowStatus.PAIR, RowStatus.SET_ASIDE)

    /**
     * How many rows of [rows] are left unticked with no reason, or with Other and no note, which
     * keeps Confirm off (SPEC R107, R154). A recurring expense's row, one recorded already and a
     * suggested pair need none.
     */
    fun rowsNeedingReason(rows: List<ReviewRow>): Int = rows.count { asideable(it) && it.setAside?.complete != true }

    /**
     * Whether a `SET_ASIDE` row left unticked carries a reason, or a note, other than the one an
     * earlier review kept for it (SPEC R154): Confirm keeps the new one, so a review that changes only
     * that has something to record.
     */
    fun reasonsChanged(d: ProfileData, rows: List<ReviewRow>): Boolean = rows.any { rr ->
        val a = rr.setAside
        rr.status == RowStatus.SET_ASIDE && !rr.include && a != null && a.complete &&
            d.importState.setAside.firstOrNull { e -> e.keys?.let { sameRow(it, rr.keys) } == true }
                ?.let { it.reason != a.reason || (it.note ?: "") != (a.note?.trim() ?: "") } == true
    }

    /** The payment a filed outflow records: the draft with the bank row's own day and amount. */
    private fun recorded(rr: ReviewRow): PaymentDraft? = rr.draft?.copy(date = rr.row.date, total = -rr.row.amount)

    /**
     * Whether the review's Confirm is on (SPEC R107): every ticked outflow is either a payment
     * whose parts add up and whose source exists (SPEC R23, R54) or a payoff of an Account that
     * exists, and none is sent into a Goal; a ticked row of money in filed as a refund is a
     * payment whose parts add up, sent into no Goal (SPEC R21). A Goal short of a row is no reason
     * to refuse: Savings pays the rest, after the warning of [rowNotices] (SPEC R54).
     */
    fun canConfirm(d: ProfileData, rows: List<ReviewRow>, breaks: List<BalanceBreak> = emptyList()): Boolean =
        rowsNeedingReason(rows) == 0 && Balances.accounted(breaks, rows) && walk(d, rows).first

    /**
     * A row the file lacks (SPEC R152), at the break [at]: ticked, filed as any row, with no bank
     * keys of its own (an empty pair stands for none), and no reason needed while ticked. [from] is
     * the break's earliest day ([BalanceBreak.from]), kept with its record. Money in goes to
     * Savings, or into a Goal, as any row of money in filed nowhere: never as a refund (SPEC R107).
     */
    fun addedRow(at: BreakId, day: LocalDate, amount: Money, payee: String, from: LocalDate): ReviewRow {
        val row = BankRow(day, amount, payee, null)
        return ReviewRow(row, BankKeys(null, ""), payee, if (amount > 0) RowStatus.INCOMING else RowStatus.READY, true, null, null, null,
            addedAt = at, addedFrom = minOf(from, day))
    }

    /**
     * What is left at [br] set aside as File incomplete, with [note] (SPEC R150, R152, R154): a row of
     * the money still missing once the rows added there by hand among [rows] are counted, of either
     * sign, unticked; a File incomplete among them is not counted, as this one takes its place.
     */
    fun fileIncomplete(br: BalanceBreak, note: String, rows: List<ReviewRow> = emptyList()): ReviewRow {
        val left = Balances.left(br, rows.filter { it.include })
        return addedRow(br.id, br.row.date, left, StoredLabels.STATEMENT_ENTRY, br.from).copy(include = false, setAside = SetAside(SetAsideReason.FILE_INCOMPLETE, note))
    }

    /**
     * The warning code of each row, in the order given, or null: the payment editor's warning
     * (Payments.draftNotice) for a ticked row filed as a payment, worked out against what the
     * ticked rows recorded before it hold, in the order [confirm] records them: [PaymentNotice.GOAL_SHORT]
     * for a Goal that holds less than it (SPEC R54, R107), [PaymentNotice.CHARGES_NOT_LOGGED] for a
     * card whose charges are not logged (SPEC R109).
     */
    fun rowNotices(d: ProfileData, rows: List<ReviewRow>): List<PaymentNotice?> = walk(d, rows).second

    /** Checks the rows by recording them on a copy, as [confirm] does, with a fixed clock and throwaway ids; the copy is dropped. */
    private fun walk(d: ProfileData, rows: List<ReviewRow>): Pair<Boolean, List<PaymentNotice?>> {
        var n = 0
        val run = run(d, rows, SIMULATION_CLOCK, { "check-${++n}" })
        return run.ok to run.notices
    }

    /** The clock a check records with: what it writes is dropped, so its instant never reaches the data. */
    private object SIMULATION_CLOCK : Clock {
        override fun today(): LocalDate = LocalDate(1970, 1, 1)
        @OptIn(kotlin.time.ExperimentalTime::class)
        override fun now() = kotlin.time.Instant.fromEpochMilliseconds(0)
    }

    /** What a run of the ticked rows came to: whether every row could be recorded, each row's notice, and the state written. */
    private class Run(val ok: Boolean, val notices: List<PaymentNotice?>, val state: ProfileData)

    /**
     * The order Confirm records the rows in (SPEC R107): oldest first, rows of one day in the
     * order the review lists them, so a charge is recorded before a later payoff that depends on
     * it (SPEC R89) and a Goal is filled before a later row takes from it. Indices into [rows].
     */
    private fun recordOrder(rows: List<ReviewRow>): List<Int> = rows.indices.sortedBy { rows[it].row.date }

    /**
     * Records every ticked row in [recordOrder] against the state as it builds, checking each
     * against what the rows before it recorded: [confirm] keeps the state, [canConfirm] and
     * [rowNotices] only the verdict and the notices, so the three never disagree. A row that
     * cannot be recorded is skipped and the run marked not ok.
     */
    private fun run(d: ProfileData, rows: List<ReviewRow>, clock: Clock, ids: () -> String, account: String? = null): Run {
        var next = d
        var ok = true
        val notices = MutableList<PaymentNotice?>(rows.size) { null }
        var rules = d.importState.payeeRules
        val keys = d.importState.importedKeys.toMutableList()
        val since = recordedSince(d, rows)
        for (i in recordOrder(rows)) {
            val rr = rows[i]
            // a row named as a receipt's pair is recorded by pairing, never as new spending, and a row
            // a payment took the keys of since the review was built, paired by hand, is recorded already (SPEC R107, R118, R119)
            if (!rr.include || rr.pairPaymentId != null || i in since) continue
            val r = rr.row
            val amt = abs(r.amount)
            val payoff = rr.payoffAccountId
            val draft = recorded(rr)
            /** Records [draft] as a payment with the row's keys. */
            fun pay(dr: PaymentDraft): ProfileData {
                val id = ids()
                val written = Payments.record(next, dr, clock, id)
                // a row added by hand holds no bank keys and is marked so (SPEC R152)
                val added = rr.addedAt != null
                return written.copy(payments = written.payments.map {
                    if (it.id != id) it else if (added) it.copy(bankKeys = null, byHand = true, addedFrom = rr.addedFrom ?: r.date) else it.copy(bankKeys = rr.keys)
                })
            }
            val written: ProfileData? = when {
                // money in is never moved into a Goal as cash (SPEC R107)
                r.amount > 0 && rr.intoGoalId != null -> null
                // money in added by hand goes to Savings, or on into its Goal, never as a refund under a category; its
                // Savings row keeps the break's earliest day, so its bank row is suggested as its pair (SPEC R107, R152, R153)
                r.amount > 0 && rr.addedAt != null -> {
                    val txId = ids()
                    val saved = Writes.savingsQuickAdd(next, amt, r.description, false, clock, txId, r.date)
                    val marked = saved.copy(transactions = saved.transactions.map { if (it.id == txId) it.copy(addedFrom = rr.addedFrom ?: r.date) else it })
                    val goal = rr.incomingGoalId?.takeIf { id -> marked.goals.any { it.id == id } }
                    if (goal == null) marked else Writes.goalQuickAdd(marked, goal, amt, r.description, clock, ids(), r.date)
                }
                // a refund: a payment of minus the row's amount, with its keys; it teaches no rule (SPEC R21, R107, R108)
                r.amount > 0 && draft != null ->
                    if (rr.incomingGoalId != null || payoff != null || !Payments.canSave(next, draft)) null else {
                        // the payment editor's warning, as for any payment (SPEC R109)
                        notices[i] = Payments.draftNotice(next, draft)
                        pay(draft)
                    }
                r.amount > 0 -> {
                    val saved = Writes.savingsQuickAdd(next, amt, r.description, false, clock, ids(), r.date)
                    // a Goal deleted while the review was open leaves the money in Savings
                    val goal = rr.incomingGoalId?.takeIf { id -> saved.goals.any { it.id == id } }
                    if (goal == null) saved else Writes.goalQuickAdd(saved, goal, amt, r.description, clock, ids(), r.date)
                }
                rr.incomingGoalId != null -> null
                // an outflow moved into a Goal that exists: Savings to the Goal, in no spent (SPEC R107, R50, R54)
                rr.intoGoalId != null -> if (draft != null || payoff != null || next.goals.none { it.id == rr.intoGoalId }) null
                    else Writes.goalQuickAdd(next, rr.intoGoalId, amt, r.description, clock, ids(), r.date)
                payoff != null && draft == null -> {
                    val acct = next.accounts.firstOrNull { it.id == payoff }
                    // R89's default: a linked Account's sweep already took the money from Savings
                    val from = acct?.let { rr.payoffFrom ?: Accounts.payoffFromDefault(it) }
                    val goalHolds = (from as? Accounts.PayoffFrom.Goal)?.let { f -> next.goals.firstOrNull { it.id == f.id }?.saved }
                    when {
                        acct == null || from == null -> null
                        // a Loan's payoff that counts as spending needs a category (SPEC R89)
                        !Accounts.canPayOff(next, acct, from, rr.payoffCategoryId) -> null
                        // a payoff from a Goal takes at most what it holds after the rows before it (SPEC R89)
                        from is Accounts.PayoffFrom.Goal && (goalHolds == null || amt > goalHolds) -> null
                        else -> Accounts.quickAdd(next, payoff, amt, Accounts.Direction.PAYMENT, r.description, from, clock, r.date, rr.payoffCategoryId, ids = ids)
                    }
                }
                draft != null && payoff == null -> if (!Payments.canSave(next, draft)) null else {
                    // a Goal short of it warns, Savings paying the rest (SPEC R54)
                    notices[i] = Payments.draftNotice(next, draft)
                    val categories = draft.parts.mapNotNull { it.categoryId }.distinct()
                    val name = payeeRuleName(r.description)
                    if (categories.size == 1 && name.isNotEmpty()) rules = rules + (name to categories.single())
                    pay(draft)
                }
                else -> null
            }
            if (written == null) { ok = false; continue }
            next = written
            // every recorded row kept once, so twins are counted (SPEC R26); a row added by hand has none (SPEC R152)
            if (rr.addedAt == null) keys.addAll(withRow(emptyList(), rr.keys))
        }
        val aside = keptSetAside(d.importState.setAside, rows, since, account)
        val state = next.copy(importState = next.importState.copy(importedKeys = keys, payeeRules = rules, lastImportDate = clock.today(), setAside = aside))
        return Run(ok, notices, state)
    }

    /**
     * The set-asides kept after Confirm (SPEC R154): [kept] less those of the `SET_ASIDE` rows ticked,
     * whose reason is released as they are recorded, with a reason changed in the review kept in its
     * place, and with each row newly left unticked with a reason added; a File incomplete difference
     * is kept with the statement's bank [account]. A row recorded since the review was built
     * ([since]) is left out.
     */
    private fun keptSetAside(kept: List<KeptSetAside>, rows: List<ReviewRow>, since: Set<Int>, account: String?): List<KeptSetAside> {
        val out = kept.toMutableList()
        for ((i, rr) in rows.withIndex()) {
            if (rr.status != RowStatus.SET_ASIDE || i in since) continue
            val at = out.indexOfFirst { e -> e.keys?.let { sameRow(it, rr.keys) } == true }
            if (at < 0) continue
            val a = rr.setAside
            if (rr.include || a == null) out.removeAt(at) else out[at] = out[at].copy(reason = a.reason, note = a.note?.trim())
        }
        for ((i, rr) in rows.withIndex()) {
            if (rr.status == RowStatus.SET_ASIDE || i in since || !asideable(rr)) continue
            val a = rr.setAside ?: continue
            // a File incomplete difference has no keys: its day and amount are kept (SPEC R154)
            out += if (rr.addedAt != null) KeptSetAside(null, a.reason, a.note?.trim()?.ifEmpty { null }, account = account, day = rr.row.date, amount = rr.row.amount)
            else KeptSetAside(keys = rr.keys, reason = a.reason, note = a.note?.trim()?.ifEmpty { null })
        }
        return out
    }

    /**
     * The rows of [rows] paired since the review was built (SPEC R119), indices: each payment holding
     * a row's keys now that held none of them then ([ReviewRow.heldAtReview]) took them since, and
     * stands for one row only, so a twin row with the same keys, as two equal coffees on one day
     * with no FITID, is still recorded. A payment's keys and a row's are of one
     * row by [sameRow]: their FITIDs when both have one. Each payment takes the row naming it as
     * its pair, else a row with the very keys it holds, else the first row of the same keys; in
     * each case a pair by hand, holding a receipt, takes a ticked row first, so a review not
     * renamed by the pair leaves the ticked row to it, and any other payment an unticked row
     * first, as [recordedSince] does, leaving the ticked row to record. A
     * row that arrived DUPLICATE is recorded when ticked (SPEC R107). A payment that took the keys
     * from one that held them then, as a merge moves them (SPEC R129), records no row: the holders
     * of a row's keys are counted, those now less those then, each payment that held them then and
     * holds them no longer cancelling one that took them since; so does each row the import kept
     * then that no payment held ([ReviewRow.unheldAtReview]), whose payment a restore from the
     * Trash brings back (SPEC R125, R127). It runs in every check of the
     * review, so the rows that did not arrive DUPLICATE are indexed once by FITID and by synthetic
     * key, and only payments whose keys meet the index are looked at.
     */
    internal fun pairedSince(d: ProfileData, rows: List<ReviewRow>): Set<Int> {
        val byFit = HashMap<String, MutableList<Int>>()
        val bySyn = HashMap<String, MutableList<Int>>()
        for (i in rows.indices) {
            val k = rows[i].keys
            if (rows[i].status == RowStatus.DUPLICATE) continue
            k.fitid?.let { byFit.getOrPut(it) { ArrayList() }.add(i) }
            bySyn.getOrPut(k.synKey) { ArrayList() }.add(i)
        }
        val before = rows.flatMapTo(HashSet()) { it.heldAtReview }
        val keysNow = d.payments.mapNotNull { p -> p.bankKeys?.let { p.id to it } }.toMap()
        // the payments that held a row's keys then and hold them no longer, each cancelling one taker once
        val left = HashSet<String>()
        val unheldTaken = HashMap<String, Int>()
        val taken = HashSet<Int>()
        for (p in d.payments) {
            val held = p.bankKeys ?: continue
            // a payment that held the keys when the review was built stands for a row recorded before it
            if (p.id in before) continue
            val bySynHeld = bySyn[held.synKey].orEmpty()
            // [sameRow]: a FITID meets rows of that FITID and rows with none sharing the synthetic key
            val same = if (held.fitid == null) bySynHeld else (byFit[held.fitid].orEmpty() + bySynHeld.filter { rows[it].keys.fitid == null }).sorted()
            if (same.isEmpty()) continue
            // its keys taken from a payment that held them then: the row it stands for was recorded before the review
            val group = rows.filter { sameRow(it.keys, held) }
            val leaver = group.flatMap { r -> r.heldAtReview.filter { id -> keysNow[id]?.let { sameRow(it, r.keys) } != true } }
                .firstOrNull { it !in left }
            if (leaver != null) { left += leaver; continue }
            // or a row the import kept then that no payment held, as a payment restored from the Trash takes back (SPEC R125, R127)
            val gk = held.fitid?.let { "fit:$it" } ?: held.synKey
            if ((unheldTaken[gk] ?: 0) < (group.maxOfOrNull { it.unheldAtReview } ?: 0)) { unheldTaken[gk] = (unheldTaken[gk] ?: 0) + 1; continue }
            // a pair by hand, holding a receipt, takes a ticked row before an unticked one when no row
            // names it: it took the row the user ticked, which Confirm would otherwise record a second
            // time (SPEC R118, R119); any other payment, a twin recorded by another review's Confirm
            // say, takes an unticked row first, as recordedSince does, the ticked one left to record
            val tickedFirst = p.receiptId != null || p.byHand
            val open = same.filter { it !in taken }.sortedBy { if (rows[it].include == tickedFirst) 0 else 1 }
            val pick = open.firstOrNull { rows[it].pairPaymentId == p.id } ?: open.firstOrNull { rows[it].keys == held } ?: open.firstOrNull() ?: continue
            taken += pick
        }
        return taken
    }

    /**
     * The rows of [rows] recorded since the review was built (SPEC R107, R119), which Confirm leaves
     * alone: those [pairedSince] finds paired since, and, by synthetic key, as many more rows that
     * did not arrive `DUPLICATE` as [recordedRows] now finds recorded beyond them, by another review's
     * Confirm say, money in and payoffs included, which no payment shows; unticked rows are taken
     * first, as they record nothing, then the rows in the review's order.
     */
    internal fun recordedSince(d: ProfileData, rows: List<ReviewRow>): Set<Int> {
        val out = HashSet(pairedSince(d, rows))
        val newly = recordedRows(d, rows.map { it.keys }).filter { rows[it].status != RowStatus.DUPLICATE }
        for ((syn, group) in newly.groupBy { rows[it].keys.synKey }) {
            val more = group.size - out.count { rows[it].keys.synKey == syn }
            if (more <= 0) continue
            val open = rows.indices.filter { rows[it].keys.synKey == syn && rows[it].status != RowStatus.DUPLICATE && it !in out }
                .filter { j -> group.any { g -> sameRow(rows[g].keys, rows[j].keys) } }
            out += open.sortedBy { if (rows[it].include) 1 else 0 }.take(more)
        }
        return out
    }

    /**
     * What the Confirm names against [d] as it stands (SPEC R107): the ticked rows' count, the money out
     * and the money in, each positive; a row naming a pair (SPEC R118), or one recorded since the
     * review was built, paired by hand or by another review's Confirm (SPEC R119), is not counted.
     */
    fun confirmSummary(d: ProfileData, rows: List<ReviewRow>): ConfirmSummary {
        val since = recordedSince(d, rows)
        val ticked = rows.filterIndexed { i, it -> it.include && it.pairPaymentId == null && i !in since }
        // set aside in this review: a row set aside before and left so counts nowhere this time (SPEC R154)
        val aside = rows.filterIndexed { i, it -> i !in since && it.status != RowStatus.SET_ASIDE && asideable(it) && it.setAside != null }
        return ConfirmSummary(
            count = ticked.size,
            moneyOut = ticked.filter { it.row.amount < 0 }.sumOf { -it.row.amount },
            moneyIn = ticked.filter { it.row.amount > 0 }.sumOf { it.row.amount },
            moneySetAside = aside.sumOf { abs(it.row.amount) },
            movedIntoGoals = ticked.filter { it.row.amount < 0 && it.intoGoalId != null }.sumOf { -it.row.amount },
        )
    }

    /**
     * Records every ticked row with the statement's day (SPEC R107): money in to Savings and on
     * into the Goal it was sent to, if that Goal still exists (SPEC R50), or as a refund; an
     * outflow as its payment with the row's keys (SPEC R21, R26) or as a payoff taking its money
     * from where the row says, else R89's default (SPEC R89, R107). A row filed under one category
     * teaches its payee that category (SPEC R108); every recorded row's keys are kept. Rows are
     * recorded oldest first, one day's in the review's order (SPEC R107). While [canConfirm] is
     * off, [d] comes back unchanged, as it does should a row then fail to record: all or nothing.
     */
    fun confirm(d: ProfileData, rows: List<ReviewRow>, clock: Clock, ids: () -> String): ProfileData = confirm(d, rows, clock, ids, emptyList(), null, null)

    /** [confirm] of a statement that gives balances: on only once its [breaks] are accounted for, keeping its closing balance for [account] (SPEC R150, R151). */
    fun confirm(
        d: ProfileData, rows: List<ReviewRow>, clock: Clock, ids: () -> String,
        breaks: List<BalanceBreak>, statement: Statement?, account: String?,
    ): ProfileData {
        if (!canConfirm(d, rows, breaks)) return d
        val run = run(d, rows, clock, ids, account)
        if (!run.ok) return d
        // the statement's closing balance kept for its account, when it is the latest (SPEC R150, R151)
        return if (statement != null) Balances.keep(run.state, statement, account) else run.state
    }
}
