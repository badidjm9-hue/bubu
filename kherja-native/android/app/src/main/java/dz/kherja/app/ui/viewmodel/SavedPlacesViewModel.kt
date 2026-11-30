package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.model.CreateAddressRequest
import dz.kherja.app.data.model.SavedAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Saved places (GET/POST/PATCH/DELETE /users/me/addresses): add, edit and
 * delete Home / Work / other addresses. The server caps saved addresses
 * at 20. Offline, the list cannot be refreshed and edits are refused with
 * an error instead of pretending they were saved.
 */
class SavedPlacesViewModel(private val api: ApiService) : ViewModel() {
    private val _places = MutableStateFlow<List<SavedAddress>>(emptyList())
    val places: StateFlow<List<SavedAddress>> = _places.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _loadFailed = MutableStateFlow(false)
    /** True when the last refresh failed, so an empty list is not shown as "none saved". */
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            try {
                _places.value = api.listSavedAddresses().data
                _loadFailed.value = false
            } catch (e: Exception) {
                _loadFailed.value = true
                _message.value = e.message
            }
        }
    }

    fun add(label: String, name: String?, addressText: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val created = api.createSavedAddress(
                    CreateAddressRequest(label = label, name = name, addressText = addressText)
                )
                _places.value = listOf(created) + _places.value
                _message.value = "saved"
                onDone()
            } catch (e: Exception) {
                _message.value = e.message
            }
        }
    }

    fun update(address: SavedAddress, name: String?, addressText: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val id = address.id ?: return@launch
            try {
                val updated = api.updateSavedAddress(
                    id,
                    CreateAddressRequest(label = address.label, name = name, addressText = addressText)
                )
                _places.value = _places.value.map { if (it.id == id) updated else it }
                _message.value = "saved"
                onDone()
            } catch (e: Exception) {
                _message.value = e.message
            }
        }
    }

    fun delete(address: SavedAddress) {
        viewModelScope.launch {
            val id = address.id ?: return@launch
            try {
                api.deleteSavedAddress(id)
                _places.value = _places.value.filterNot { it.id == id }
                _message.value = "deleted"
            } catch (e: Exception) {
                _message.value = e.message
            }
        }
    }
}
