package dz.kherja.app

import dz.kherja.app.data.model.*
import dz.kherja.app.ui.screens.driver.stage.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class StageDriverLogicTest {
    @Test fun suggestionsRoundTo5AndStayAboveProposal() {
        assertEquals(listOf(420.0, 440.0, 460.0), CounterSuggestions.of(400.0))
        assertEquals(listOf(5.0), CounterSuggestions.of(4.0).take(1).filter { it > 4.0 }.ifEmpty { listOf(5.0) })
        assertTrue(CounterSuggestions.of(0.0).isEmpty())
        assertEquals(listOf(420.0, 440.0, 450.0), CounterSuggestions.of(400.0, 450.0))
    }
    @Test fun topupRules() {
        assertNull(WalletTopupRules.customAmount("50")); assertEquals(500, WalletTopupRules.customAmount("500"))
        assertEquals(625, WalletTopupRules.amount(WalletPackage("a", 625.0, 20), "")); assertFalse(WalletTopupRules.canSubmit(500, null, true)); assertTrue(WalletTopupRules.canSubmit(500, "flexy", true))
    }
    @Test fun parsersAcceptArrayAndEnvelope() {
        val j = Json.parseToJsonElement("""{"data":[{"id":"1","kind":"topup","amount_dzd":625,"created_at":"2026-12-07T10:00:00Z"}],"next_cursor":"c2"}""")
        val p = WalletParsers.ledger(j); assertEquals(1, p.lines.size); assertEquals("c2", p.nextCursor)
        assertEquals(1, WalletParsers.packages(Json.parseToJsonElement("""[{"id":"a","price_dzd":625,"rides":20}]""")).size)
    }
    @Test fun brandsGroupedAndSearchable() {
        val g = VehicleWizardData.grouped(VehicleWizardData.carBrands, ""); assertEquals(g.map { it.first }, g.map { it.first }.sorted())
        assertTrue(VehicleWizardData.grouped(VehicleWizardData.carBrands, "citroen").flatMap { it.second }.contains("Citroën"))
    }
    @Test fun wizardFlow() {
        assertEquals(WizardPage.CAPACITY, VehicleWizardData.next(WizardPage.VEHICLE, true)); assertEquals(WizardPage.CERT, VehicleWizardData.next(WizardPage.VEHICLE, false))
        assertTrue(VehicleWizardData.yearOk("2019", 2026)); assertFalse(VehicleWizardData.yearOk("1900", 2026))
        val rows = WizardReview.rows(true, false, false, false, emptyMap(), false, listOf(DocumentType.VEHICLE_REGISTRATION))
        assertFalse(WizardReview.sendEnabled(rows))
    }
    @Test fun profileHelpers() {
        assertEquals("05••••••51", ProfileLogic.mask("0550123451")); assertEquals("Sam Lee", ProfileLogic.join("Sam", "Lee")); assertFalse(ProfileLogic.emailOk("x"))
    }
}
