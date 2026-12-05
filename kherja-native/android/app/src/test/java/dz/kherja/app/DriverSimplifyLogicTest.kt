package dz.kherja.app

import android.content.SharedPreferences
import dz.kherja.app.data.repository.PinLogic
import dz.kherja.app.ui.screens.driver.glass.REQUEST_WINDOW_S
import dz.kherja.app.ui.screens.driver.glass.clockText
import dz.kherja.app.ui.viewmodel.ActiveJobStore
import dz.kherja.app.ui.viewmodel.EarningsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules added by the driver simplification pass (design/status/driver_flow_audit.md). */
class DriverSimplifyLogicTest {
    // ---- earnings: cash fares are not in the server ledger (gross_dzd) -> reconcile with the trips list
    @Test fun earnings_trusts_server_when_it_already_covers_the_trips() {
        val r = EarningsLogic.reconcile(1000.0, 150.0, listOf(600.0, 400.0), 15)
        assertEquals(1000.0, r.gross, 0.001); assertEquals(150.0, r.commission, 0.001); assertEquals(850.0, r.net, 0.001); assertFalse(r.estimated)
    }

    @Test fun earnings_cash_rides_with_zero_server_gross_are_counted_and_commission_estimated() {
        // Probe against a local backend: one completed 700 DZD cash ride -> gross_dzd 0, trips[0].fare_dzd 700.
        val r = EarningsLogic.reconcile(0.0, 0.0, listOf(700.0), 15)
        assertEquals(700.0, r.gross, 0.001); assertEquals(105.0, r.commission, 0.001); assertEquals(595.0, r.net, 0.001); assertTrue(r.estimated)
    }

    @Test fun earnings_without_a_known_rate_does_not_invent_a_commission() {
        val r = EarningsLogic.reconcile(0.0, 0.0, listOf(700.0), null)
        assertEquals(700.0, r.gross, 0.001); assertEquals(0.0, r.commission, 0.001); assertFalse(r.estimated)
    }

    @Test fun earnings_empty_period_is_zero() {
        val r = EarningsLogic.reconcile(0.0, 0.0, emptyList(), 15)
        assertEquals(0.0, r.gross, 0.001); assertEquals(0.0, r.net, 0.001); assertFalse(r.estimated)
    }

    // ---- delivery PIN: current servers omit pin_length from driver responses
    @Test fun pin_length_known_only_for_4_or_6() {
        assertTrue(PinLogic.lengthKnown(6)); assertTrue(PinLogic.lengthKnown(4))
        assertFalse(PinLogic.lengthKnown(null)); assertFalse(PinLogic.lengthKnown(5))
    }

    @Test fun pin_flexible_entry_accepts_six_digit_and_legacy_four_digit_pins() {
        assertTrue(PinLogic.isCompleteFlexible("048213"))
        assertTrue(PinLogic.isCompleteFlexible("4829"))
        assertFalse(PinLogic.isCompleteFlexible("48213")); assertFalse(PinLogic.isCompleteFlexible("")); assertFalse(PinLogic.isCompleteFlexible("04821a"))
    }

    // ---- countdown: the real server window is 120 s (backend OFFER_TTL_SEC / request expires_at), not the old 18 s
    @Test fun request_window_matches_the_server() = assertEquals(120, REQUEST_WINDOW_S)

    @Test fun clock_text_is_minutes_and_seconds_never_negative() {
        assertEquals("2:00", clockText(120)); assertEquals("1:05", clockText(65)); assertEquals("0:09", clockText(9)); assertEquals("0:00", clockText(-3))
    }

    // ---- active job pointer survives a restart (kind:id only)
    private class FakePrefs : SharedPreferences {
        val m = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = m
        override fun getString(k: String, d: String?) = m[k] as String? ?: d
        override fun getStringSet(k: String, d: MutableSet<String>?) = d
        override fun getInt(k: String, d: Int) = d; override fun getLong(k: String, d: Long) = d; override fun getFloat(k: String, d: Float) = d; override fun getBoolean(k: String, d: Boolean) = d
        override fun contains(k: String) = m.containsKey(k)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(k: String, v: String?) = apply { m[k] = v }
            override fun remove(k: String) = apply { m.remove(k) }
            override fun putStringSet(k: String, v: MutableSet<String>?) = this; override fun putInt(k: String, v: Int) = this; override fun putLong(k: String, v: Long) = this
            override fun putFloat(k: String, v: Float) = this; override fun putBoolean(k: String, v: Boolean) = this
            override fun clear() = apply { m.clear() }
            override fun commit() = true; override fun apply() {}
        }
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test fun active_job_store_round_trips_and_clears() {
        val store = ActiveJobStore(FakePrefs())
        assertNull(store.read())
        store.save("parcel", "abc-123")
        assertEquals("parcel" to "abc-123", store.read())
        store.clear(); assertNull(store.read())
    }

    @Test fun active_job_store_without_prefs_is_a_harmless_no_op() {
        val store = ActiveJobStore(null)
        store.save("goods", "x"); assertNull(store.read()); store.clear()
    }
}
