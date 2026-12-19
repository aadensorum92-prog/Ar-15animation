package com.ar15studio.filament.engine

import android.content.Context
import android.net.Uri
import android.opengl.Matrix
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceView
import com.ar15studio.filament.model.CameraPreset
import com.ar15studio.filament.model.PartNodeInfo
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.GestureDetector
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * Core native Android 3D PBR rendering engine built on Google Filament (Vulkan-first).
 *
 * Rendering pipeline highlights:
 * - Vulkan backend (auto-fallback to OpenGL ES 3.0+)
 * - Filmic HDR Color Grading (ACES-style rolloff for realistic gunmetal & specular highlights)
 * - Ultra-quality SSAO with Bent Normals (grounds machined flutes, lugs & receiver pockets)
 * - Temporal Anti-Aliasing (TAA) + FXAA
 * - Subtle HDR Bloom + 2048px Directional PCF & Contact Shadows
 * - Physical Camera Exposure (f/16, 1/125s, ISO 100)
 */
class Ar15FilamentEngine(
    private val context: Context,
    private val surfaceView: SurfaceView,
    private val onProgressTick: (Float) -> Unit
) {
    companion object {
        init {
            Filament.init()
            Gltfio.init()
            Utils.init()
        }
    }

    val backendName: String
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: View
    private val camera: Camera
    private val cameraEntity: Int

    private val uiHelper: UiHelper
    private val displayHelper: DisplayHelper
    private var swapChain: SwapChain? = null

    private val materialProvider: UbershaderProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader

    private val lightingRig: StudioLightingRig
    private val rigController: ModelRigController

    private var manipulator: Manipulator
    private var gestureDetector: GestureDetector

    private var currentAsset: FilamentAsset? = null
    private var colorGrading: ColorGrading? = null

    private val choreographer = Choreographer.getInstance()
    private var isRendering = false
    private var isPlaying = true
    private var playbackSpeed = 0.25f
    private var cycleProgress = 0f
    private var lastFrameNanos = 0L

    private val eyePos = DoubleArray(3)
    private val centerPos = DoubleArray(3)
    private val upVec = DoubleArray(3)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRendering) return
            choreographer.postFrameCallback(this)

            if (lastFrameNanos != 0L && isPlaying && currentAsset != null) {
                val dtSec = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
                    .coerceIn(0f, 0.05f)
                cycleProgress = (cycleProgress + dtSec * playbackSpeed * 0.35f) % 1.0f
                rigController.applyCycleProgress(cycleProgress)
                onProgressTick(cycleProgress)
            }
            lastFrameNanos = frameTimeNanos

            // Update orbital studio camera from Manipulator
            manipulator.getLookAt(eyePos, centerPos, upVec)
            camera.lookAt(
                eyePos[0], eyePos[1], eyePos[2],
                centerPos[0], centerPos[1], centerPos[2],
                upVec[0], upVec[1], upVec[2]
            )

            val sc = swapChain ?: return
            if (renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(view)
                renderer.endFrame()
            }
        }
    }

    init {
        // Prefer Vulkan for lowest draw-call overhead and best PBR shader throughput on modern Android GPUs
        val (createdEngine, name) = runCatching {
            Engine.Builder().backend(Engine.Backend.VULKAN).build() to "Vulkan"
        }.getOrElse {
            Engine.Builder().backend(Engine.Backend.OPENGL).build() to "OpenGL ES 3.0"
        }
        engine = createdEngine
        backendName = name

        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()

        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity).apply {
            // Physical photographic studio exposure
            setExposure(16.0f, 1.0f / 125.0f, 100.0f)
        }

        view.scene = scene
        view.camera = camera
        configureHyperRealisticPipeline()

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine, true)

        lightingRig = StudioLightingRig(engine, scene).apply {
            setup(context.assets)
        }
        rigController = ModelRigController(engine, scene)

        manipulator = buildManipulator(1920, 1080, CameraPreset.STUDIO_PROFILE)
        gestureDetector = GestureDetector(surfaceView, manipulator)

        displayHelper = DisplayHelper(context)
        uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
            renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    swapChain?.let { engine.destroySwapChain(it) }
                    swapChain = engine.createSwapChain(surface)
                    displayHelper.attach(renderer, surfaceView.display)
                }

                override fun onDetachedFromSurface() {
                    displayHelper.detach()
                    swapChain?.let {
                        engine.destroySwapChain(it)
                        engine.flushAndWait()
                        swapChain = null
                    }
                }

                override fun onResized(width: Int, height: Int) {
                    view.viewport = Viewport(0, 0, width, height)
                    val aspect = width.toDouble() / max(1, height).toDouble()
                    camera.setProjection(38.0, aspect, 0.02, 25.0, Camera.Fov.VERTICAL)
                    manipulator.setViewport(width, height)
                }
            }
            attachTo(surfaceView)
        }
    }

    private fun configureHyperRealisticPipeline() {
        // 1. Filmic HDR Tone Mapping & Subtle Studio Grading
        colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.Filmic())
            .contrast(1.07f)
            .saturation(1.04f)
            .build(engine)
        view.colorGrading = colorGrading

        // 2. Anti-Aliasing: FXAA + Temporal Anti-Aliasing (eliminates specular shimmer on rails/lugs)
        view.antiAliasing = View.AntiAliasing.FXAA
        view.temporalAntiAliasingOptions = view.temporalAntiAliasingOptions.apply {
            enabled = true
            feedback = 0.08f
            filterWidth = 1.0f
        }

        // 3. Screen-Space Ambient Occlusion (Ultra quality + Bent Normals for machined crevices)
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
            enabled = true
            quality = View.QualityLevel.ULTRA
            upsampling = View.QualityLevel.HIGH
            bentNormals = true
            radius = 0.16f
            intensity = 1.35f
            bias = 0.0005f
            bilateralThreshold = 0.05f
        }

        // 4. Subtle Specular Bloom (realistic metallic rim gleam without foggy washout)
        view.bloomOptions = view.bloomOptions.apply {
            enabled = true
            strength = 0.08f
            threshold = true
            levels = 5
            lensFlare = false
        }

        // 5. High-Precision Shadow Filtering + Dithering (eliminates dark studio gradient banding)
        view.setShadowType(View.ShadowType.PCF)
        view.dithering = View.Dithering.TEMPORAL
        view.isPostProcessingEnabled = true
    }

    private fun buildManipulator(width: Int, height: Int, preset: CameraPreset): Manipulator {
        return Manipulator.Builder()
            .targetPosition(preset.target[0], preset.target[1], preset.target[2])
            .orbitHomePosition(preset.eye[0], preset.eye[1], preset.eye[2])
            .viewport(max(1, width), max(1, height))
            .zoomSpeed(0.015f)
            .orbitSpeed(0.0045f, 0.0045f)
            .build(Manipulator.Mode.ORBIT)
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return true
    }

    fun start() {
        if (!isRendering) {
            isRendering = true
            lastFrameNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    fun stop() {
        isRendering = false
        choreographer.removeFrameCallback(frameCallback)
    }

    /**
     * Attempts to load a bundled default rifle from `assets/models/ar15_cutaway.glb`.
     */
    fun tryLoadBundledModel(): Pair<Boolean, List<PartNodeInfo>> {
        return runCatching {
            val bytes = context.assets.open("models/ar15_cutaway.glb").use { it.readBytes() }
            val parts = loadGlbBytes(bytes)
            true to parts
        }.getOrElse {
            false to emptyList()
        }
    }

    /**
     * Loads any user-selected .GLB file from Android storage (Storage Access Framework).
     */
    fun loadGlbFromUri(uri: Uri): List<PartNodeInfo> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected .GLB file.")
        return loadGlbBytes(bytes)
    }

    private fun loadGlbBytes(bytes: ByteArray): List<PartNodeInfo> {
        unloadCurrentAsset()

        val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            rewind()
        }

        val asset = assetLoader.createAsset(buffer)
            ?: error("Invalid or corrupted .GLB binary.")

        resourceLoader.loadResources(asset)
        asset.releaseSourceData()

        // Normalize model to a 1.0m studio stage centered at origin (0, 0, 0)
        normalizeAssetToStudioStage(asset)

        scene.addEntities(asset.entities)
        currentAsset = asset

        val parts = rigController.bind(asset)
        cycleProgress = 0f
        rigController.applyCycleProgress(0f)
        return parts
    }

    private fun normalizeAssetToStudioStage(asset: FilamentAsset) {
        val tm = engine.transformManager
        val rootInst = tm.getInstance(asset.root)
        val box = asset.boundingBox
        val half = box.halfExtent
        val center = box.center
        val maxExtent = maxOf(half[0], half[1], half[2]).coerceAtLeast(0.001f)
        val scale = 0.65f / maxExtent

        val transform = FloatArray(16)
        Matrix.setIdentityM(transform, 0)
        Matrix.scaleM(transform, 0, scale, scale, scale)
        Matrix.translateM(transform, 0, -center[0], -center[1], -center[2])
        tm.setTransform(rootInst, transform)
    }

    private fun unloadCurrentAsset() {
        currentAsset?.let { asset ->
            scene.removeEntities(asset.entities)
            assetLoader.destroyAsset(asset)
            currentAsset = null
        }
    }

    fun hasEmbeddedAnimation(): Boolean = rigController.hasEmbeddedAnimation()

    fun setPlaying(playing: Boolean) {
        isPlaying = playing
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed
    }

    fun scrubTo(progress: Float) {
        cycleProgress = progress.coerceIn(0f, 1f)
        rigController.applyCycleProgress(cycleProgress)
    }

    fun setCutawayEnabled(enabled: Boolean): List<PartNodeInfo> =
        rigController.setCutawayEnabled(enabled)

    fun togglePartVisibility(entity: Int): List<PartNodeInfo> =
        rigController.togglePartVisibility(entity)

    fun setExplodeFactor(factor: Float) {
        rigController.setExplodeFactor(factor, cycleProgress)
    }

    fun setCameraPreset(preset: CameraPreset) {
        val w = surfaceView.width.coerceAtLeast(1)
        val h = surfaceView.height.coerceAtLeast(1)
        manipulator = buildManipulator(w, h, preset)
        gestureDetector = GestureDetector(surfaceView, manipulator)
    }

    fun setIblIntensity(intensity: Float) = lightingRig.setIblIntensity(intensity)
    fun setIblRotation(degrees: Float) = lightingRig.setIblRotationDegrees(degrees)
    fun setKeyLightLux(lux: Float) = lightingRig.setKeyLightLux(lux)

    fun setSsaoEnabled(enabled: Boolean) {
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
            this.enabled = enabled
        }
    }

    fun setBloomEnabled(enabled: Boolean) {
        view.bloomOptions = view.bloomOptions.apply {
            this.enabled = enabled
        }
    }

    fun destroy() {
        stop()
        uiHelper.detach()
        unloadCurrentAsset()
        lightingRig.destroy()
        colorGrading?.let { engine.destroyColorGrading(it) }
        resourceLoader.evictResourceData()
        resourceLoader.destroy()
        assetLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}
