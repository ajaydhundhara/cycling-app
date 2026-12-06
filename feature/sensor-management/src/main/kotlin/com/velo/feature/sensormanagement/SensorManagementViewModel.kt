package com.velo.feature.sensormanagement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.CscFeatures
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorDevice
import com.velo.core.model.UnitSystem
import com.velo.domain.repository.sensor.ScanFailure
import com.velo.domain.repository.sensor.SensorScanException
import com.velo.domain.usecase.ForgetSensorUseCase
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveBluetoothAvailabilityUseCase
import com.velo.domain.usecase.ObserveSavedSensorsUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PreviewSensorUseCase
import com.velo.domain.usecase.RefreshBluetoothAvailabilityUseCase
import com.velo.domain.usecase.SaveSensorResult
import com.velo.domain.usecase.SaveSensorUseCase
import com.velo.domain.usecase.SavedSensor
import com.velo.domain.usecase.ScanForSensorsUseCase
import com.velo.domain.usecase.SensorPreview
import com.velo.domain.usecase.UpdateWheelCircumferenceResult
import com.velo.domain.usecase.UpdateWheelCircumferenceUseCase
import com.velo.domain.usecase.defaultSensorName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class ScanUiState(
    val isScanning: Boolean = false,
    /** Sensors found by the last scan that are not saved yet, strongest first. */
    val found: List<DiscoveredSensor> = emptyList(),
    val failure: ScanFailure? = null,
    /** True once a scan finished without finding anything new. */
    val finishedEmpty: Boolean = false,
)

/** A sensor being checked live: a new one before saving, or a saved one ("Test"). */
data class PreviewUiState(
    val address: String,
    val name: String,
    val isSaved: Boolean,
    val preview: SensorPreview? = null,
) {
    /**
     * What the sensor can measure: from its CSC Feature characteristic, or, if it has none,
     * from the data it actually sent. Null until known; never guessed.
     */
    val capabilities: CscFeatures?
        get() {
            val p = preview ?: return null
            p.status?.features?.let { return it }
            if (p.notificationCount == 0) return null
            return CscFeatures(wheelRevolutionData = p.speedMps != null, crankRevolutionData = p.cadenceRpm != null)
        }
}

data class WheelEditorState(val input: String, val invalid: Boolean = false)

enum class SensorMessage { SAVED, SAVE_FAILED, NO_CAPABILITY, FORGOTTEN, WHEEL_SAVED }

data class SensorManagementUiState(
    val bluetooth: BluetoothAvailability,
    val saved: List<SavedSensor>,
    val scan: ScanUiState,
    val preview: PreviewUiState?,
    val wheelCircumferenceMm: Int,
    val unitSystem: UnitSystem,
    val wheelEditor: WheelEditorState? = null,
    val confirmForget: SensorDevice? = null,
    val message: SensorMessage? = null,
)

@HiltViewModel
class SensorManagementViewModel @Inject constructor(
    observeBluetooth: ObserveBluetoothAvailabilityUseCase,
    private val refreshBluetooth: RefreshBluetoothAvailabilityUseCase,
    observeSavedSensors: ObserveSavedSensorsUseCase,
    observeBicycleSettings: ObserveBicycleSettingsUseCase,
    observeUserPreferences: ObserveUserPreferencesUseCase,
    private val scanForSensors: ScanForSensorsUseCase,
    private val previewSensor: PreviewSensorUseCase,
    private val saveSensor: SaveSensorUseCase,
    private val forgetSensor: ForgetSensorUseCase,
    private val updateWheelCircumference: UpdateWheelCircumferenceUseCase,
) : ViewModel() {

    private val scan = MutableStateFlow(ScanUiState())
    private val preview = MutableStateFlow<PreviewUiState?>(null)
    private val local = MutableStateFlow(LocalState())

    private data class LocalState(
        val wheelEditor: WheelEditorState? = null,
        val confirmForget: SensorDevice? = null,
        val message: SensorMessage? = null,
    )

    private var scanJob: Job? = null
    private var previewJob: Job? = null

    private val saved = observeSavedSensors()

    val uiState: StateFlow<SensorManagementUiState?> = combine(
        combine(observeBluetooth(), saved, scan) { bt, s, sc -> Triple(bt, s, sc) },
        preview,
        observeBicycleSettings().map { it.wheelCircumferenceMm },
        observeUserPreferences().map { it.unitSystem },
        local,
    ) { (bluetooth, savedSensors, scanState), previewState, wheel, units, localState ->
        val savedAddresses = savedSensors.map { it.device.deviceAddress }.toSet()
        SensorManagementUiState(
            bluetooth = bluetooth,
            saved = savedSensors,
            scan = scanState.copy(found = scanState.found.filter { it.address !in savedAddresses }),
            preview = previewState?.let { it.copy(isSaved = it.address in savedAddresses) },
            wheelCircumferenceMm = wheel,
            unitSystem = units,
            wheelEditor = localState.wheelEditor,
            confirmForget = localState.confirmForget,
            message = localState.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshBluetooth() = refreshBluetooth.invoke()

    fun startScan() {
        if (scanJob?.isActive == true) return
        stopPreview()
        scan.value = ScanUiState(isScanning = true)
        scanJob = viewModelScope.launch {
            // Scans are battery hungry and Android throttles frequent starts: stop after a fixed window.
            withTimeoutOrNull(SCAN_WINDOW_MILLIS) {
                scanForSensors()
                    .catch { e ->
                        val failure = (e as? SensorScanException)?.failure ?: ScanFailure.INTERNAL_ERROR
                        scan.value = scan.value.copy(isScanning = false, failure = failure)
                    }
                    .collect { found -> scan.value = scan.value.copy(found = found) }
            }
            scan.value = scan.value.copy(isScanning = false, finishedEmpty = scan.value.found.isEmpty() && scan.value.failure == null)
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scan.value = scan.value.copy(isScanning = false)
    }

    /** Connects to [address] and shows its live data (scanning stops: it slows connection setup). */
    fun openPreview(address: String, name: String?) {
        stopScan()
        previewJob?.cancel()
        val shownName = name?.takeIf { it.isNotBlank() } ?: defaultSensorName(address)
        preview.value = PreviewUiState(address, shownName, isSaved = false)
        previewJob = viewModelScope.launch {
            previewSensor(address).collect { p -> preview.value = preview.value?.copy(preview = p) }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        preview.value = null
    }

    fun saveSensorBeingPreviewed() {
        val current = preview.value ?: return
        val capabilities = current.capabilities ?: return
        viewModelScope.launch {
            val message = when (saveSensor(current.address, current.name, capabilities)) {
                is SaveSensorResult.Saved -> SensorMessage.SAVED
                SaveSensorResult.NoCscCapability -> SensorMessage.NO_CAPABILITY
                is SaveSensorResult.Failed -> SensorMessage.SAVE_FAILED
            }
            local.value = local.value.copy(message = message)
            if (message == SensorMessage.SAVED) stopPreview()
        }
    }

    fun askForget(device: SensorDevice) {
        local.value = local.value.copy(confirmForget = device)
    }

    fun dismissForget() {
        local.value = local.value.copy(confirmForget = null)
    }

    fun confirmForget() {
        val device = local.value.confirmForget ?: return
        if (preview.value?.address == device.deviceAddress) stopPreview()
        viewModelScope.launch {
            forgetSensor(device.id)
            local.value = local.value.copy(confirmForget = null, message = SensorMessage.FORGOTTEN)
        }
    }

    fun openWheelEditor(currentMm: Int) {
        local.value = local.value.copy(wheelEditor = WheelEditorState(currentMm.toString()))
    }

    fun onWheelInputChange(input: String) {
        local.value = local.value.copy(wheelEditor = WheelEditorState(input.filter(Char::isDigit).take(4)))
    }

    fun saveWheel() {
        val editor = local.value.wheelEditor ?: return
        val mm = editor.input.toIntOrNull()
        if (mm == null) {
            local.value = local.value.copy(wheelEditor = editor.copy(invalid = true))
            return
        }
        viewModelScope.launch {
            local.value = when (updateWheelCircumference(mm)) {
                UpdateWheelCircumferenceResult.Saved -> local.value.copy(wheelEditor = null, message = SensorMessage.WHEEL_SAVED)
                UpdateWheelCircumferenceResult.OutOfRange -> local.value.copy(wheelEditor = editor.copy(invalid = true))
            }
        }
    }

    fun dismissWheelEditor() {
        local.value = local.value.copy(wheelEditor = null)
    }

    fun onMessageShown() {
        local.value = local.value.copy(message = null)
    }

    companion object {
        const val SCAN_WINDOW_MILLIS = 20_000L
    }
}
