# Proposed rules borrowed from other finance apps (2026-12-06)

Proposals for the owner. Ruled on 2026-12-06: P1 to P8 accepted as recommended, and written into `SPEC.md` as R150 to R154 and changes to R26, R43, R107, R108, R118, R128 and R129; P9 stays out. Each is written in the spec's rule shape, numbered P1 to P9. Once the owner rules on a proposal, it goes into the spec through **Changing a rule**, under the next free rule number. The contradiction check against `SPEC.md` at `main` (4e460ae) closes the file.

Sources: Actual Budget (MIT), GnuCash and KMyMoney (GPL-2.0+), HomeBank (GPL-2.0+), Firefly III (AGPL-3.0, ideas only), My Expenses and Ivy Wallet (GPL-3.0), hledger and Beancount (balance assertions). Licences are recalled, not yet checked; each will be checked before any code is copied.

Owner answers, 2026-12-06: the balance check runs both checks (inside the file and from one statement to the next); it is built right after PR E as its own PR; which balances the owner's bank files carry is answered later.

## P1 · Statement balance check (new rule, section 13)

**Rule:** When a statement gives balances, the import review checks two things before Confirm. First, inside the file: its opening balance plus its rows equals its closing balance; with a balance column, each row's balance equals the row before it plus the row's amount. Second, from one statement to the next: the balance at the last day the previous statement of the same account covered equals the balance this statement gives for that day, worked out as this statement's closing balance less its rows after that day, so an overlapping export checks too. The app keeps one closing balance and its day per account, and nothing else from the file.

**Default:** A difference inside the file is shown on the review with the row where the running balance first breaks, and must be accounted for (P3) before Confirm. A gap between statements is a note the user can dismiss (owner, 2026-12-06): keeping up with one's movements is the user's job, and Tesoriere is not built on statements. A file with no balance shows no check and says so in one line.

**Why:** A file that does not add up was not read whole. Rows may have been dropped, an amount misread, or the export cut short, and every figure built on it would be wrong without anyone seeing it.

**Values:**

| File gives | Inside-file check | From the last statement |
|---|---|---|
| CSV with a balance column | each row | yes, keyed by the account the file names (P2) |
| CSV with an opening and a closing balance | whole file | yes, keyed as above |
| OFX (closing balance `LEDGERBAL`, account `ACCTID`) | none: OFX gives no opening balance | yes |
| no balance | none | none |

**Not:** An automatic adjustment row that makes the figures match, as GnuCash and Actual write on reconciliation: it is the very difference that must not fall through. Comparing with Savings: Savings is the money not set aside, not the bank's balance (R49).

**Since:** proposed 2026-12-06

## P2 · Which account a statement belongs to (new rule, section 13)

**Rule:** An OFX statement names its account by `ACCTID`. A CSV statement names it by an IBAN found in the lines above its header; otherwise the review asks once which account the file is ("Which account is this?"), offering the accounts seen before and a new name, and keeps the answer with the file's header so the next file with the same header is matched again.

**Default:** As written. The question shows only when the file gives balances, since without balances there is nothing to compare.

**Why:** P1's second check compares like with like; a current account's statement following a card's would always differ.

**Not:** Matching by file name: banks name exports by date.

## P3 · Every bank row accounted for (change to R107)

**Rule:** Each row of a statement leaves the review in exactly one state: recorded, paired, recorded already (`DUPLICATE`, or `RECURRING` when its expense's sweep moved the money, R63), or set aside with a reason. An unticked `READY` or `INCOMING` row needs a reason, and Confirm stays off until each has one (R12's completeness case). Confirm names the money out, the money in and the money set aside, and their sum equals the file's net movement.

**Default:** The reasons are "Between my own accounts", "Not mine", "Already counted" and "Other" with a note. The reason is kept with the row's keys, so the row arrives as set aside, not as new, on the next import.

**Why:** Owner, 2026-12-06: "Discrepancies need to be justified and cannot fall through." Today an unticked row simply goes unrecorded, with nothing saying why.

**Not:** Forcing every row to be recorded: a transfer to one's own savings account is not spending.

## P4 · A row the file lacks (new rule, section 13)

**Rule:** When P1's inside-file check breaks at a row, the review offers "Add the missing row" at that place: a day, an amount and a payee, filed like any other row. A row added by hand carries no bank keys and is marked as added. If the file still does not add up, the difference can be set aside under "File incomplete" with a note (P3).

**Why:** The file cannot be fixed inside the app, but what it lacks can be accounted for.

## P5 · Cash from a cash machine into a Goal (change to R107)

**Rule:** A ticked outflow can be filed into a Goal. Its amount then moves from Savings into the Goal (R50) and counts as no spending, and later cash payments are logged by hand from that Goal (R54). Filed under a category, such as a "Cash" category the user creates, it counts as spending at once.

**Default:** As written; the review offers both.

**Why:** Owner, 2026-12-06: a withdrawal "can either be counted as an expense (the user creates a 'Cash' category) or add up towards a Goal (with or without a limit)".

**Not:** A cash Account: R85 rules out a second pool that would count the same euro twice.

## P6 · A hand-logged payment suggested as its bank row's pair (change to R118 and R129)

**Rule:** A payment logged by hand (R01's second job), holding no receipt, no bank keys and a total above zero, is suggested as the pair of a bank row whose total is equal to the cent and dated the same day or up to 3 days after, just as a receipt's payment is (R118). Confirming the pair adds the row's bank keys to the payment and records no new spending. R129's merge also takes a hand-logged payment in place of a receipt payment.

**Default:** Equal totals only, with no tolerance: a coffee logged as 1.20 that the bank shows as 1.30 is a different purchase, or the user can pair them by hand (R40).

**Why:** Today R118 names only receipt payments. A coffee logged by hand and its bank row a week later arrive as `READY` and ticked, so one Confirm counts it twice. This is the duplicate catching that Actual and HomeBank do, kept as a suggestion the user confirms (R37).

**Not:** Fuzzy matching on the payee's words: hand-logged payees seldom match bank text, and matching on them would hide two equal purchases (R26 Not).

## P7 · Payee rules the user can see and edit (extends R108)

**Rule:** The rules R108 learns are listed in the statement settings, each as rule name → category, and each can be changed or deleted. The user can add a rule of their own, "description contains ..." → category.

**Why:** A wrong rule learned once otherwise pre-fills the wrong category on every statement, with no place to fix it (Actual, HomeBank and Firefly III all show their rules).

**Not:** Rules that act on anything but the category, such as Firefly III's rename, tag or split actions. That is more than one person's budget needs.

## P8 · Bank file fixtures (extends R43)

**Rule:** Each bank format the owner uses gets a synthetic fixture written by hand to its layout (separator, encoding, header words, where the balances sit), named by the layout, never by the bank, and never copied or derived from a real export (owner, 2026-12-06: no sensitive or personal data ever reaches GitHub). It is tested for its rows and, under P1, for its balances, as hledger and Beancount test their importers on sample files.

## P9 · Not proposed, and why

| Idea | Source | Why not |
|---|---|---|
| Category suggestions learned from history | GnuCash, Beancount's smart_importer | R108 Not: "Guessing a category from a payee's words: a wrong guess files spending where the user never put it." Only if the owner reverses that. |
| Porting loans, recurring payments, backups and the app lock | My Expenses, Ivy Wallet | Already specified (R60–R73, R85–R111, R130–R148) and built in the engine with phase 1's tests; phase 2b only adds their screens, which R14 and R16 keep as Tesoriere's own design. This corrects the 2026-12-06 table. |
| Their screens or look | all | R14 and R16. |
| Server sync, bank connections | Firefly III, Actual | R08. |
| Column mapping by position, per-bank profiles | KMyMoney, My Expenses | R105: "never by position". P2's remembered header serves the account question only. |
| Receipt scanning | My Expenses | Chatelaine supplies the receipts (R27). |
| QIF import | My Expenses, GnuCash | R103 reads CSV and OFX; worth adding only if a bank of the owner's exports QIF alone. |

## Contradiction check against SPEC.md (main, 4e460ae)

| Proposal | Rule touched | Finding | Resolution |
|---|---|---|---|
| P1, P3 | O-R12 Inform, never block | Blocking Confirm could read as blocking a choice | R12's Not names incomplete data as the allowed case: an unexplained difference or a row with no reason is incomplete data, not a choice about money. The gap between statements only informs. No contradiction once P3 is worded as completeness. |
| P3 | D-R107 | Unticked rows today need nothing; Confirm's label names out and in only | R107 is rewritten: the reason step, the set-aside total and the new state. Its Acceptance gains a case. |
| P3 | D-R26 | A set-aside row must not come back as new | Its keys are kept with the reason, as a recorded row's are; R26's counting rule takes set-aside rows as recorded. |
| P5 | D-R107 | R107 keeps Confirm off while "a ticked outflow is ... sent into a Goal" | Contradicts as written. R107 drops that condition for P5's case and keeps it for a refund sent into a Goal. |
| P5 | D-R85 Not | A cash Account is ruled out | No contradiction: P5 uses a Goal. |
| P6 | D-R118, D-R129 | Both require the payment to hold a receipt | Both widen to "a receipt, or logged by hand". R37's table stays for receipts; hand payments match equal totals only. |
| P6 | D-R38 | "Whichever arrives first" is written for receipts | It gains the hand-logged row: the bank row completes the payment, and the payment keeps its own parts. |
| P2, P4, P7 | O-R13, D-R16 | New screens and words: the account question, Add the missing row, the reasons, the rules list | Mocked and shown to the owner before building, as for every screen. |
| P1 | D-R141, D-R130 | A stored closing balance per account is new data | Stored with the Profile and carried in the backup. Schema 1 is still edited in place until Task 19's first install (phase 2 plan), so no migration yet. |
| P1 | D-R08 | none | Offline: read from the file. |
| P8 | Personal data (README) | Real exports must not enter the public repository | Fixtures are synthetic, written by hand; real exports stay in a git-ignored folder; `publish_check` refuses the private deny-list's terms. |
| P7 | D-R108 | A user-written rule might read as "guessing" | No contradiction: the user sets it; R108's Not is about the app guessing. |
