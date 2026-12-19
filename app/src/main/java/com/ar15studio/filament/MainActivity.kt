package com.ar15studio.filament

import android.annotation.SuppressLint
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ar15studio.filament.engine.Ar15FilamentEngine
import com.ar15studio.filament.model.CycleStage
import com.ar15studio.filament.model.StudioUiState
import com.ar15studio.filament.ui.StudioHud

class MainActivity : ComponentActivity() {

    private var filamentEngine: Ar15FilamentEngine? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            var uiState by remember { mutableStateOf(StudioUiState()) }

            val glbPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                val engine = filamentEngine ?: return@rememberLauncherForActivityResult
                runCatching {
                    val parts = engine.loadGlbFromUri(uri)
                    val displayName = resolveDisplayName(uri) ?: "Custom_AR15.glb"
                    uiState = uiState.copy(
                        modelName = displayName,
                        isModelLoaded = true,
                        hasEmbeddedAnimation = engine.hasEmbeddedAnimation(),
                        parts = parts,
                        cutawayEnabled = false,
                        explodeFactor = 0f,
                        progress = 0f,
                        currentStage = CycleStage.FEEDING
                    )
                }.onFailure { err ->
                    Toast.makeText(
                        this@MainActivity,
                        "Failed to load .GLB: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            val engine = Ar15FilamentEngine(
                                context = ctx,
                                surfaceView = this,
                                onProgressTick = { p ->
                                    uiState = uiState.copy(
                                        progress = p,
                                        currentStage = CycleStage.fromProgress(p)
                                    )
                                }
                            )
                            filamentEngine = engine
                            setOnTouchListener { _, ev -> engine.onTouchEvent(ev) }

                            post {
                                val (loaded, parts) = engine.tryLoadBundledModel()
                                uiState = uiState.copy(
                                    backendName = engine.backendName,
                                    isModelLoaded = loaded,
                                    modelName = if (loaded) "ar15_cutaway.glb" else "No .GLB Loaded",
                                    hasEmbeddedAnimation = if (loaded) engine.hasEmbeddedAnimation() else false,
                                    parts = parts
                                )
                                engine.start()
                            }
                        }
                    }
                )

                StudioHud(
                    state = uiState,
                    onPickGlb = { glbPicker.launch(arrayOf("*/*")) },
                    onTogglePlay = {
                        val next = !uiState.isPlaying
                        filamentEngine?.setPlaying(next)
                        uiState = uiState.copy(isPlaying = next)
                    },
                    onScrub = { p ->
                        filamentEngine?.setPlaying(false)
                        filamentEngine?.scrubTo(p)
                        uiState = uiState.copy(
                            isPlaying = false,
                            progress = p,
                            currentStage = CycleStage.fromProgress(p)
                        )
                    },
                    onSelectStage = { stage ->
                        filamentEngine?.setPlaying(false)
                        filamentEngine?.scrubTo(stage.startProgress)
                        uiState = uiState.copy(
                            isPlaying = false,
                            progress = stage.startProgress,
                            currentStage = stage
                        )
                    },
                    onSelectSpeed = { speed ->
                        filamentEngine?.setPlaybackSpeed(speed)
                        uiState = uiState.copy(playbackSpeed = speed)
                    },
                    onToggleCutaway = {
                        val next = !uiState.cutawayEnabled
                        val updatedParts = filamentEngine?.setCutawayEnabled(next) ?: uiState.parts
                        uiState = uiState.copy(cutawayEnabled = next, parts = updatedParts)
                    },
                    onExplodeChange = { factor ->
                        filamentEngine?.setExplodeFactor(factor)
                        uiState = uiState.copy(explodeFactor = factor)
                    },
                    onCameraPreset = { preset ->
                        filamentEngine?.setCameraPreset(preset)
                        uiState = uiState.copy(activeCamera = preset)
                    },
                    onIblIntensityChange = { v ->
                        filamentEngine?.setIblIntensity(v)
                        uiState = uiState.copy(iblIntensity = v)
                    },
                    onIblRotationChange = { deg ->
                        filamentEngine?.setIblRotation(deg)
                        uiState = uiState.copy(iblRotationDeg = deg)
                    },
                    onKeyLightChange = { lux ->
                        filamentEngine?.setKeyLightLux(lux)
                        uiState = uiState.copy(keyLightLux = lux)
                    },
                    onToggleSsao = { enabled ->
                        filamentEngine?.setSsaoEnabled(enabled)
                        uiState = uiState.copy(ssaoEnabled = enabled)
                    },
                    onToggleBloom = { enabled ->
                        filamentEngine?.setBloomEnabled(enabled)
                        uiState = uiState.copy(bloomEnabled = enabled)
                    },
                    onTogglePartVisibility = { entity ->
                        val updatedParts = filamentEngine?.togglePartVisibility(entity) ?: uiState.parts
                        uiState = uiState.copy(parts = updatedParts)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        filamentEngine?.start()
    }

    override fun onPause() {
        super.onPause()
        filamentEngine?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        filamentEngine?.destroy()
        filamentEngine = null
    }

    private fun resolveDisplayName(uri: android.net.Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return uri.lastPathSegment
    }
}
