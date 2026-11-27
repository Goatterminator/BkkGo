package hu.bkkmenetrend.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A BKK forgalmi hírek valódi HTML-formátumú szövegein. */
@RunWith(RobolectricTestRunner::class)
class HtmlTest {
    private val sample1 = "<ul><li>A <strong>20E</strong>, a <strong>30-as</strong>, a <strong>30A</strong>, a <strong>32-es</strong> és a <strong>230-as autóbusz</strong> Keleti pályaudvar, illetve Örs vezér tere irányú Vágány utca / Róbert Károly körút megállóját hátrébb, a felüljáró alá helyezik át. </li></ul>"
    private val sample2 = "<ul><li>A <strong>281-es autóbusz</strong> terelve közlekedik, nem érinti a <em>Haller utca / Mester utca</em> és a <em>Ferencvárosi rendelőintézet</em> megállót a Ferencvárosi rendelőintézet felé.</li></ul>\n<p>Megjegyzés:</p>\n<p>A járati ideiglenesen megáll a Haller utcában a Mester utca előtt.</p>"

    @Test fun convertsListsAndBold() {
        val a = sample1.htmlToAnnotated()
        println("[" + a.text + "]")
        assertFalse(a.text.contains("<"))
        assertTrue(a.text.startsWith("• A 20E, a 30-as"))
        assertTrue(a.spanStyles.isNotEmpty()) // félkövér részek
    }

    @Test fun convertsParagraphs() {
        val a = sample2.htmlToAnnotated()
        println("[" + a.text + "]")
        assertFalse(a.text.contains("<"))
        assertTrue(a.text.contains("Megjegyzés:"))
        assertTrue(a.text.contains("\n"))
        assertFalse(sample2.htmlToPlain().contains("<"))
    }

    @Test fun capitalizes() = assertEquals("Megállóáthelyezés", "megállóáthelyezés".capitalizeFirst())
}
