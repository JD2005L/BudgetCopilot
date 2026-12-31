package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every shop, amount and number here is made up. */
class BankFileTest {
    private fun day(d: Int) = LocalDate.of(2030, 1, d)
    private fun read(s: String, asked: Kind? = null) = readBankFile(s.toByteArray(), asked)

    private val sgml = """
        OFXHEADER:100
        DATA:OFXSGML
        VERSION:102
        CHARSET:1252

        <OFX><SIGNONMSGSRSV1><SONRS><LANGUAGE>ENG</SONRS></SIGNONMSGSRSV1>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>CAD<BANKACCTFROM><BANKID>000000000<ACCTID>99887766<ACCTTYPE>CHECKING</BANKACCTFROM>
        <BANKTRANLIST><DTSTART>20300101<DTEND>20300131
        <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20300105120000[-5:EST]<TRNAMT>-12.34<FITID>A1<NAME>MADE UP &amp; SONS<MEMO>POINT OF SALE</STMTTRN>
        <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20300107<TRNAMT>1480.00<FITID>A2<NAME>PRETEND PAY
        <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>nonsense<TRNAMT>-1.00<FITID>A3</STMTTRN>
        </BANKTRANLIST><LEDGERBAL><BALAMT>2001.10<DTASOF>20300131</LEDGERBAL><AVAILBAL><BALAMT>1900.00<DTASOF>20300131</AVAILBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
    """.trimIndent()

    @Test fun readsAnOldStyleQuickenFile() {
        val f = read(sgml)
        val s = f.statements.single()
        assertEquals(Format.OFX, f.format)
        assertEquals(Kind.CHEQUING, s.kind)
        assertEquals(listOf(Entry(day(5), Cents(-1234), "MADE UP & SONS POINT OF SALE", "A1"), Entry(day(7), Cents(148000), "PRETEND PAY", "A2")), s.entries)
        assertEquals(Cents(200110), s.balance)
        assertEquals(day(31), s.balanceOn)
        assertEquals("the line with no date is counted, not hidden", 1, f.skipped)
    }

    @Test fun readsAnXmlCardFile() {
        val s = read(
            "<?xml version=\"1.0\"?><OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST><STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20300109</DTPOSTED>" +
                "<TRNAMT>-5.00</TRNAMT><FITID>9</FITID><NAME>IMAGINARY CAFE</NAME></STMTTRN></BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>",
        ).statements.single()
        assertEquals(Kind.CARD, s.kind)
        assertEquals(Entry(day(9), Cents(-500), "IMAGINARY CAFE", "9"), s.entries.single())
        assertNull(s.balance)
    }

    @Test fun readsCsvWithHeadings() {
        val f = read(
            "Filter,Date,Description,Sub-description,Status,Type of Transaction,Amount\r\n" +
                "\"All\",2030-01-09,\"Imaginary, Cafe\",Tap,pending,Debit,5.00\r\n" +
                "\"All\",2030-01-08,Payment,-,posted,Credit,\"1,100.00\"\r\n",
            Kind.CARD,
        )
        assertEquals(listOf(Entry(day(9), Cents(-500), "Imaginary, Cafe Tap", pending = true), Entry(day(8), Cents(110000), "Payment")), f.statements.single().entries)
    }

    @Test fun readsCsvWithTwoAmountColumnsAndABalance() {
        val s = read("Date,Description,Withdrawals,Deposits,Balance\n01/05/2030,Shop,12.34,,87.66\n01/20/2030,Pay,,100.00,187.66\n").statements.single()
        assertEquals(listOf(Cents(-1234), Cents(10000)), s.entries.map { it.amount })
        assertEquals(Cents(18766), s.balance)
        assertEquals(day(20), s.balanceOn)
    }

    @Test fun readsCsvWithNoHeadings() {
        val s = read("1/14/2030,-12.34,-,\"POS Purchase\",\"MADE UP SHOP\"\n1/15/2030,100.00,-,\"Deposit\",\"PRETEND PAY\"\n").statements.single()
        assertEquals(listOf(Entry(day(14), Cents(-1234), "POS Purchase MADE UP SHOP"), Entry(day(15), Cents(10000), "Deposit PRETEND PAY")), s.entries)
    }

    @Test fun saysNoToAnythingElse() {
        for (junk in listOf("", "<html><body>Sign in</body></html>", "%PDF-1.7", "a,b\nc,d")) assertThrows(junk, UnreadableFile::class.java) { read(junk) }
    }

    @Test fun aListWithNothingInItIsStillAList() {
        for (empty in listOf("Date,Description,Amount", "Date,Description,Amount\n,,\n")) assertEquals(emptyList<Entry>(), read(empty).statements.single().entries)
    }

    @Test fun amountsHoweverTheyAreWritten() {
        val same = listOf("-1234.56", "-$1,234.56", "($1,234.56)", "1,234.56-", "\u22121 234,56", "-1234.560")
        for (s in same) assertEquals(s, Cents(-123456), money(s))
        assertEquals(Cents(123400), money("1,234"))
        assertEquals(Cents(50), money(".50"))
        for (s in listOf("", "-", "abc", "1.2.3", "12.345")) assertNull(s, money(s))
    }

    @Test fun importingTwiceChangesNothing() {
        val file = read(sgml).statements.single().entries
        val once = merge(emptyList(), file)
        assertEquals(once, merge(once, file))
        // The same days as a CSV, which has no numbers from the bank and other words.
        val csv = file.map { it.copy(id = null, name = "other words") }
        assertEquals(once, merge(once, csv))
        assertEquals("and the other way round, the numbers are kept", setOf("A1", "A2"), merge(csv, file).map { it.id }.toSet())
    }

    @Test fun twoEqualCoffeesStayTwo() {
        val coffee = Entry(day(3), Cents(-400), "IMAGINARY CAFE")
        val two = merge(emptyList(), listOf(coffee, coffee))
        assertEquals(2, two.size)
        assertEquals(2, merge(two, listOf(coffee, coffee)).size)
        assertEquals(3, merge(two, listOf(coffee, coffee, coffee)).size)
        val numbered = listOf(coffee.copy(id = "1"), coffee.copy(id = "2"))
        assertEquals("different numbers are different entries", 3, merge(numbered, listOf(coffee.copy(id = "3"))).size)
    }

    @Test fun pendingEntriesGiveWay() {
        val hold = Entry(day(9), Cents(-10000), "FUEL HOLD", pending = true)
        val posted = Entry(day(10), Cents(-4210), "FUEL")
        assertEquals(listOf(posted), merge(listOf(hold), listOf(posted, Entry(day(8), Cents(-1), "X"))).filter { it.name != "X" })
        assertTrue("an older file leaves it alone", hold in merge(listOf(hold), emptyList()))
    }

    @Test fun descriptionsHoldNothingPersonal() {
        val shown = describe(sgml.toByteArray()) + describe("Date,Description,Amount,Jane Doe 4455\n2030-01-09,Imaginary Cafe,-5.00,x\n".toByteArray())
        for (secret in listOf("SONS", "PRETEND", "99887766", "12.34", "1480", "2001", "Imaginary", "Jane", "Doe", "4455", "A1", "2030")) assertFalse(secret, secret in shown)
        for (kept in listOf("<LEDGERBAL>", "<STMTTRN>   x3", "<TRNTYPE>DEBIT", "VERSION:102", "Headings: Date | Description | Amount")) assertTrue(kept, kept in shown)
    }

    @Test fun alertsAreReadAndHidden() {
        val text = "A purchase of $1,012.34 was made at Imaginary Cafe #12 on your card ending 4455."
        assertEquals(AlertFacts(Cents(101234), "Imaginary Cafe #12"), readAlert(text))
        assertEquals("A purchase of $#,###.## was made at [hidden] ### on your card ending ####.", hide(text))
        // The size of an amount is hidden too, and a date keeps its shape.
        assertEquals("#.## | -#.## | #,###.## | ##.##.#### | ####-##-##", hide("1480.05 | -65.00 | 12,480.05 | 24.12.2026 | 2026-12-24"))
        assertEquals("Hi [hidden], a deposit", hide("Hi Zoë, a deposit"))
        assertEquals(AlertFacts(null, null), readAlert("Sign in to see it"))
    }
}
