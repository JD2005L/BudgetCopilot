package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private fun e(name: String) = Entry(LocalDate.of(2027, 1, 2), Cents(-5_000), name)
    private val people = People(listOf(
        e("INTERAC E-TRANSFER SENT TO ROBIN EXAMPLE"), e("INTERAC E-TRANSFER FROM SASHA-LEE SAMPLE 883120"), e("E-TRANSFER RENT"), e("MB-TRANSFER TO SAVINGS"), e("TOYTOWN GROCERY"), e("PAYPAL NETFLIX"),
    ))

    @Test fun `people in transfers get a stand-in and shops keep their name`() {
        val facts = "2027-01-02 -$50.00 INTERAC E-TRANSFER SENT TO ROBIN EXAMPLE\n-$50.00 TOYTOWN GROCERY\nBill: Rent, every month"
        val sent = people.hide(facts)
        assertTrue(sent, "robin" !in sent.lowercase() && "example" !in sent.lowercase())
        assertTrue(sent, "TOYTOWN GROCERY" in sent && "Bill: Rent" in sent && "Person 1" in sent)
    }

    @Test fun `a question by first name is about the same person, and the answer has the name back`() {
        val asked = people.hideAll("How much did I send Robin? And robin example's rent?")
        assertEquals("How much did I send Person 1? And Person 1's rent?", asked)
        assertEquals("You sent Robin Example $50.", people.show("You sent Person 1 $50."))
        assertEquals("Person 9", people.show("Person 9"))
    }
}
