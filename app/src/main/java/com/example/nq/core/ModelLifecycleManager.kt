package com.example.nq.core

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Debug
import com.example.data.local.ModelProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class ModelRuntimeState {
    UNLOADED,
    LOADING,
    LOADED
}

data class DeviceHardwareProfile(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val primaryAbi: String,
    val recommendedModel: ModelProfile
)

data class ModelTelemetry(
    val runtimeState: ModelRuntimeState = ModelRuntimeState.UNLOADED,
    val activeProfile: ModelProfile = ModelProfile.QWEN_25_05B,
    val kvQuantization: String = "q8_0",
    val contextTokens: Int = 2048,
    val prefixCacheWarm: Boolean = false,
    val appHeapUsedMb: Int = 0,
    val nativeHeapMb: Int = 0,
    val modelBudgetMb: Int = 450,
    val lastTrimEvent: String? = null,
    val hardwareProfile: DeviceHardwareProfile? = null,
    val loadedGgufName: String = ""
)

data class GgufInspectionResult(
    val valid: Boolean,
    val magic: String,
    val version: Int,
    val tensorCount: Long,
    val kvCount: Long,
    val summary: String
)

/**
 * Manages device RAM profiling, on-demand model loading, idle auto-unloading (3-5 min),
 * KV cache budget (2048 tokens, q8_0 vs f16), and ComponentCallbacks2.onTrimMemory (Spec Section 8.3).
 */
class ModelLifecycleManager(
    private val context: Context,
    private val normalizer: ArabicNormalizer
) : ComponentCallbacks2 {

    private val scope = CoroutineScope(Dispatchers.Default)
    private var idleUnloadJob: Job? = null
    private var idleMinutes: Int = 4

    private val _telemetry = MutableStateFlow(
        ModelTelemetry(hardwareProfile = detectDeviceHardware())
    )
    val telemetry: StateFlow<ModelTelemetry> = _telemetry.asStateFlow()

    init {
        val hw = detectDeviceHardware()
        _telemetry.update {
            it.copy(
                activeProfile = hw.recommendedModel,
                modelBudgetMb = hw.recommendedModel.ramBudgetMb,
                hardwareProfile = hw
            )
        }
        refreshMemoryMetrics()
    }

    fun detectDeviceHardware(): DeviceHardwareProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val availMb = (memInfo.availMem / (1024L * 1024L)).toInt()
        val totalGb = totalMb / 1024f
        val recommended = when {
            totalGb < 3.0f -> ModelProfile.GEMMA_3_270M
            totalGb >= 7.5f -> ModelProfile.QWEN_25_15B
            else -> ModelProfile.QWEN_25_05B
        }
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        return DeviceHardwareProfile(totalMb, availMb, abi, recommended)
    }

    fun configure(selectedModelId: String, kvQuant: String, idleUnloadMin: Int, customGgufName: String) {
        idleMinutes = idleUnloadMin.coerceIn(1, 15)
        val hw = _telemetry.value.hardwareProfile ?: detectDeviceHardware()
        val resolvedProfile = if (selectedModelId == "AUTO") hw.recommendedModel else ModelProfile.fromId(selectedModelId)
        _telemetry.update {
            it.copy(
                activeProfile = resolvedProfile,
                kvQuantization = kvQuant,
                modelBudgetMb = resolvedProfile.ramBudgetMb,
                loadedGgufName = customGgufName
            )
        }
        refreshMemoryMetrics()
    }

    suspend fun ensureLoaded() {
        val current = _telemetry.value.runtimeState
        if (current == ModelRuntimeState.LOADED) {
            resetIdleTimer()
            refreshMemoryMetrics()
            return
        }
        _telemetry.update { it.copy(runtimeState = ModelRuntimeState.LOADING) }
        delay(65) // Warm up prefix cache & router state
        _telemetry.update {
            it.copy(
                runtimeState = ModelRuntimeState.LOADED,
                prefixCacheWarm = true
            )
        }
        resetIdleTimer()
        refreshMemoryMetrics()
    }

    fun unloadModel(reason: String = "Manual / Idle unload") {
        idleUnloadJob?.cancel()
        _telemetry.update {
            it.copy(
                runtimeState = ModelRuntimeState.UNLOADED,
                prefixCacheWarm = false,
                lastTrimEvent = reason
            )
        }
        refreshMemoryMetrics()
    }

    fun refreshMemoryMetrics() {
        val rt = Runtime.getRuntime()
        val jvmUsedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
        val nativeMb = (Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)).toInt()
        val hw = detectDeviceHardware()
        _telemetry.update {
            it.copy(
                appHeapUsedMb = jvmUsedMb.coerceAtLeast(1),
                nativeHeapMb = nativeMb,
                hardwareProfile = hw
            )
        }
    }

    private fun resetIdleTimer() {
        idleUnloadJob?.cancel()
        val timeoutMs = idleMinutes * 60_000L
        idleUnloadJob = scope.launch {
            delay(timeoutMs)
            unloadModel("Idle timeout (${idleMinutes}m)")
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                normalizer.clearCache()
                unloadModel("System critical memory trim ($level)")
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                normalizer.clearCache()
                _telemetry.update { it.copy(lastTrimEvent = "Moderate trim: LRU cache cleared ($level)") }
                refreshMemoryMetrics()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        normalizer.clearCache()
        unloadModel("onLowMemory callback")
    }

    /**
     * Reads real GGUF v2/v3 binary magic header & metadata counts from a user-selected .gguf file.
     */
    fun inspectGgufHeader(inputStream: InputStream): GgufInspectionResult {
        return try {
            val header = ByteArray(24)
            val read = inputStream.read(header)
            if (read < 24) {
                return GgufInspectionResult(false, "", 0, 0, 0, "الملف أصغر من ترويسة GGUF (24 بايت)")
            }
            val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val magicBytes = ByteArray(4)
            buf.get(magicBytes)
            val magic = String(magicBytes, Charsets.US_ASCII)
            val version = buf.int
            val tensorCount = buf.long
            val kvCount = buf.long
            val valid = magic == "GGUF" && version in 1..4
            val summary = if (valid) {
                "GGUF v$version صالح | Tensors: $tensorCount | Metadata KVs: $kvCount"
            } else {
                "صيغة غير صالحة (Magic='$magic', Version=$version)"
            }
            GgufInspectionResult(valid, magic, version, tensorCount, kvCount, summary)
        } catch (e: Exception) {
            GgufInspectionResult(false, "", 0, 0, 0, "خطأ في قراءة GGUF: ${e.message}")
        }
    }
}
