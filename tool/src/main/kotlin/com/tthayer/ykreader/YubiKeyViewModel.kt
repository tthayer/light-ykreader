package com.tthayer.ykreader

import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.nfc.LightNfc
import com.thelightphone.sdk.nfc.LightNfcAvailability
import com.thelightphone.sdk.nfc.LightNfcReaderConfig
import com.thelightphone.sdk.nfc.LightNfcTechnology
import com.tthayer.ykreader.oath.OathCode
import com.tthayer.ykreader.oath.OathSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** UI state for the YubiKey reader screen. */
sealed interface YubiKeyUiState {
    /** Idle: waiting for the user to start a read. */
    data object Idle : YubiKeyUiState

    /** NFC reader mode is armed and waiting for a tap (or a tapped key is being read). */
    data object Reading : YubiKeyUiState

    /** Codes read successfully. [codes] is empty if the key has no credentials. */
    data class Loaded(val codes: List<OathCode>) : YubiKeyUiState

    /** The read failed. */
    data class Failed(val message: String) : YubiKeyUiState
}

class YubiKeyViewModel(private val nfc: LightNfc) : LightViewModel<Unit>() {

    private val _state = MutableStateFlow<YubiKeyUiState>(YubiKeyUiState.Idle)
    val state: StateFlow<YubiKeyUiState> = _state.asStateFlow()

    private val reader = nfc.newReader(
        LightNfcReaderConfig(
            // Security keys answer over NFC-A or NFC-B. Skipping the NDEF check
            // keeps the platform from probing the key before our APDUs run.
            technologies = setOf(LightNfcTechnology.NfcA, LightNfcTechnology.NfcB),
            skipNdefCheck = true,
            presenceCheckDelayMs = 2_000,
        )
    )

    private var readJob: Job? = null

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        // Arm the reader automatically so a tap just works.
        if (readJob?.isActive != true) read()
    }

    override fun onScreenHide(screen: SimpleLightScreen<Unit>) = cancelRead()

    override fun onAppPause() = cancelRead()

    /** Arms NFC reader mode and reads OATH codes from the next tapped key. */
    fun read() {
        if (readJob?.isActive == true) return

        val availability = nfc.availability
        if (!availability.isReady) {
            _state.value = YubiKeyUiState.Failed(availability.unavailableMessage())
            return
        }

        _state.value = YubiKeyUiState.Reading
        readJob = viewModelScope.launch {
            try {
                val codes = reader.withIsoDep { card ->
                    card.timeoutMs = CARD_TIMEOUT_MS
                    OathSession(card::transceive).calculateAll(epochSeconds())
                }
                _state.value = YubiKeyUiState.Loaded(codes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = YubiKeyUiState.Failed(e.message ?: "Could not read key")
            }
        }
    }

    fun cancelRead() {
        readJob?.cancel()
        readJob = null
        if (_state.value is YubiKeyUiState.Reading) {
            _state.value = YubiKeyUiState.Idle
        }
    }

    private fun epochSeconds(): Long = System.currentTimeMillis() / 1000

    private companion object {
        /** Give a slow key room to compute and answer each APDU. */
        const val CARD_TIMEOUT_MS = 7_000
    }
}

private fun LightNfcAvailability.unavailableMessage(): String = when (this) {
    LightNfcAvailability.Ready -> "NFC is ready."
    LightNfcAvailability.Disabled -> "Turn on NFC in Settings, then try again."
    LightNfcAvailability.PermissionMissing -> "This tool doesn't have access to NFC."
    LightNfcAvailability.Unsupported -> "This phone can't use NFC."
}
