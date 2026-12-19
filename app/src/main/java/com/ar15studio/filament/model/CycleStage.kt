package com.ar15studio.filament.model

/**
 * The 8 canonical stages of the AR-15 Direct-Impingement operating cycle.
 * Normalized timeline [0.0f .. 1.0f] maps directly to either an embedded glTF
 * animation track or the rig-space node kinematics controller.
 */
enum class CycleStage(
    val index: Int,
    val title: String,
    val startProgress: Float,
    val endProgress: Float,
    val summary: String
) {
    FEEDING(
        index = 1,
        title = "Feeding",
        startProgress = 0.00f,
        endProgress = 0.125f,
        summary = "Buffer spring drives BCG forward; lower bolt lug strips top 5.56 round from magazine."
    ),
    CHAMBERING(
        index = 2,
        title = "Chambering",
        startProgress = 0.125f,
        endProgress = 0.25f,
        summary = "Cartridge rides up feed ramps into chamber; extractor snaps over case rim."
    ),
    LOCKING(
        index = 3,
        title = "Locking",
        startProgress = 0.25f,
        endProgress = 0.375f,
        summary = "Carrier cam track rotates 7-lug bolt head 22.5° into barrel extension lugs."
    ),
    FIRING(
        index = 4,
        title = "Firing",
        startProgress = 0.375f,
        endProgress = 0.50f,
        summary = "Trigger sear releases hammer; hammer drives firing pin into primer."
    ),
    UNLOCKING(
        index = 5,
        title = "Unlocking",
        startProgress = 0.50f,
        endProgress = 0.625f,
        summary = "Gas travels via gas tube into gas key, expanding in piston chamber to cam bolt open."
    ),
    EXTRACTING(
        index = 6,
        title = "Extracting",
        startProgress = 0.625f,
        endProgress = 0.75f,
        summary = "Rearward BCG travel pulls spent brass casing out of the chamber under extractor tension."
    ),
    EJECTING(
        index = 7,
        title = "Ejecting",
        startProgress = 0.75f,
        endProgress = 0.875f,
        summary = "Spring-loaded plunger ejector pivots spent case clear of the ejection port."
    ),
    COCKING(
        index = 8,
        title = "Cocking",
        startProgress = 0.875f,
        endProgress = 1.00f,
        summary = "BCG rides over hammer, compressing buffer spring until disconnector/sear catches."
    );

    companion object {
        fun fromProgress(progress: Float): CycleStage {
            val clamped = progress.coerceIn(0f, 0.9999f)
            return entries.firstOrNull { clamped >= it.startProgress && clamped < it.endProgress }
                ?: FEEDING
        }
    }
}

enum class CameraPreset(
    val label: String,
    val eye: FloatArray,
    val target: FloatArray
) {
    STUDIO_PROFILE(
        label = "Full Profile",
        eye = floatArrayOf(0.0f, 0.12f, 1.85f),
        target = floatArrayOf(0.0f, 0.0f, 0.0f)
    ),
    RECEIVER_CUTAWAY(
        label = "Receiver",
        eye = floatArrayOf(0.08f, 0.06f, 0.72f),
        target = floatArrayOf(0.05f, 0.02f, 0.0f)
    ),
    BOLT_LOCKUP(
        label = "Bolt & Lugs",
        eye = floatArrayOf(0.26f, 0.08f, 0.42f),
        target = floatArrayOf(0.18f, 0.04f, 0.0f)
    ),
    FIRE_CONTROL(
        label = "FCG / Trigger",
        eye = floatArrayOf(-0.04f, -0.05f, 0.46f),
        target = floatArrayOf(-0.02f, -0.06f, 0.0f)
    )
}

data class PartNodeInfo(
    val entity: Int,
    val name: String,
    val isExteriorShell: Boolean,
    val isVisible: Boolean
)

data class StudioUiState(
    val modelName: String = "No .GLB Loaded",
    val isModelLoaded: Boolean = false,
    val hasEmbeddedAnimation: Boolean = false,
    val backendName: String = "Vulkan",
    val isPlaying: Boolean = true,
    val playbackSpeed: Float = 0.25f,
    val progress: Float = 0.0f,
    val currentStage: CycleStage = CycleStage.FEEDING,
    val cutawayEnabled: Boolean = false,
    val explodeFactor: Float = 0.0f,
    val iblIntensity: Float = 38_000f,
    val iblRotationDeg: Float = 25f,
    val keyLightLux: Float = 115_000f,
    val ssaoEnabled: Boolean = true,
    val bloomEnabled: Boolean = true,
    val activeCamera: CameraPreset = CameraPreset.STUDIO_PROFILE,
    val parts: List<PartNodeInfo> = emptyList(),
    val statusMessage: String? = null
)
