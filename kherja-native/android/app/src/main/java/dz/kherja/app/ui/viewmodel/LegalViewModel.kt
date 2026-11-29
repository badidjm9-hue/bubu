package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.StoredLegalDocument
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.LegalDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Privacy policy + terms of service (GET /privacy, GET /terms, AR/FR/EN).
 * Fetched from the server and cached in Room; offline the cached copy is
 * shown and labelled as cached — never presented as freshly fetched.
 */
class LegalViewModel(
    private val api: ApiService,
    private val db: KherjaDatabase
) : ViewModel() {
    private val _document = MutableStateFlow<LegalDocument?>(null)
    val document: StateFlow<LegalDocument?> = _document.asStateFlow()

    private val _isCachedCopy = MutableStateFlow(false)
    val isCachedCopy: StateFlow<Boolean> = _isCachedCopy.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun load(kind: String, language: Language) {
        viewModelScope.launch {
            _isLoading.value = true
            _isCachedCopy.value = false
            val lang = language.code
            try {
                val fresh = if (kind == "privacy") api.getPrivacy(lang) else api.getTerms(lang)
                _document.value = fresh
                db.legalDao().insert(
                    StoredLegalDocument(
                        id = "$kind:$lang", kind = kind, lang = lang,
                        title = fresh.title, updatedAt = fresh.updatedAt, body = fresh.body,
                        cachedAtMillis = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                // Offline: fall back to the cached copy, labelled as such.
                val cached = db.legalDao().get(kind, lang)
                if (cached != null) {
                    _document.value = LegalDocument(lang = cached.lang, title = cached.title, updatedAt = cached.updatedAt, body = cached.body)
                    _isCachedCopy.value = true
                } else {
                    _document.value = null
                }
            } finally {
                _isLoading.value = false
            }
        }
    }
}
