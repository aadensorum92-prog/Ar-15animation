package com.ar15studio.filament.engine

import android.content.res.AssetManager
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.utils.KTX1Loader
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Configures a photographic 3-point softbox lighting rig + HDR Image-Based Lighting (IBL)
 * tuned specifically for dark anodized aluminum, DLC/nitride steel, brushed stainless, and brass.
 */
class StudioLightingRig(
    private val engine: Engine,
    private val scene: Scene
) {
    private var indirectLight: IndirectLight? = null
    private var skybox: Skybox? = null
    private var iblBundle: KTX1Loader.IndirectLightBundle? = null
    private var skyboxBundle: KTX1Loader.SkyboxBundle? = null

    val keyLightEntity: Int = EntityManager.get().create()
    val rimLightEntity: Int = EntityManager.get().create()
    val fillLightEntity: Int = EntityManager.get().create()

    fun setup(assets: AssetManager, iblAssetName: String = "studio_softbox") {
        loadIblOrFallback(assets, iblAssetName)
        buildStudioLights()
    }

    /**
     * Loads a prefiltered .ktx HDRI studio softbox cubemap generated via Filament's `cmgen`.
     * If the asset is not yet bundled in `assets/envs/`, builds a calibrated spherical-harmonics
     * dark-studio fallback so the app launches cleanly with crisp metallic reflections.
     */
    private fun loadIblOrFallback(assets: AssetManager, envName: String) {
        val iblPath = "envs/${envName}_ibl.ktx"
        val skyPath = "envs/${envName}_skybox.ktx"

        val iblLoaded = runCatching {
            val iblBytes = readAssetBytes(assets, iblPath)
            val bundle = KTX1Loader.createIndirectLight(engine, iblBytes)
            val loadedLight = bundle.indirectLight
            if (loadedLight != null) {
                iblBundle = bundle
                indirectLight = loadedLight.apply {
                    intensity = 38_000f
                }
                scene.indirectLight = indirectLight
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!iblLoaded) {
            // 3-band spherical harmonics mimicking overhead studio softbox + subtle warm floor bounce
            val studioShBands = floatArrayOf(
                0.78f, 0.80f, 0.86f,
                0.32f, 0.34f, 0.38f,
                0.45f, 0.46f, 0.50f,
                0.15f, 0.14f, 0.12f,
                0.10f, 0.11f, 0.13f,
                0.12f, 0.12f, 0.14f,
                0.18f, 0.19f, 0.22f,
                -0.08f, -0.08f, -0.07f,
                0.14f, 0.13f, 0.11f
            )
            indirectLight = IndirectLight.Builder()
                .irradiance(3, studioShBands)
                .intensity(38_000f)
                .build(engine)
            scene.indirectLight = indirectLight
        }

        val skyLoaded = runCatching {
            val skyBytes = readAssetBytes(assets, skyPath)
            val bundle = KTX1Loader.createSkybox(engine, skyBytes)
            val loadedSky = bundle.skybox
            if (loadedSky != null) {
                skyboxBundle = bundle
                skybox = loadedSky
                scene.skybox = skybox
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!skyLoaded) {
            // Deep matte obsidian studio backdrop (#0B0E13)
            skybox = Skybox.Builder()
                .color(0.012f, 0.015f, 0.022f, 1.0f)
                .build(engine)
            scene.skybox = skybox
        }
    }

    private fun buildStudioLights() {
        // 1. Primary Overhead Key Softbox (5600K daylight, high-res soft shadows + contact shadows)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.98f, 0.99f, 1.00f)
            .intensity(115_000f)
            .direction(-0.35f, -0.82f, -0.45f)
            .castShadows(true)
            .shadowOptions(
                LightManager.ShadowOptions().apply {
                    mapSize = 2048
                    shadowCascades = 2
                    screenSpaceContactShadows = true
                    stepCount = 12
                    maxShadowDistance = 0.35f
                    constantBias = 0.0008f
                    normalBias = 0.8f
                }
            )
            .build(engine, keyLightEntity)
        scene.addEntity(keyLightEntity)

        // 2. Warm Specular Rim / Edge Kicker (4300K, carves metallic silhouette on receiver & rails)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.00f, 0.86f, 0.72f)
            .intensity(65_000f)
            .direction(0.55f, -0.25f, 0.78f)
            .castShadows(false)
            .build(engine, rimLightEntity)
        scene.addEntity(rimLightEntity)

        // 3. Cool Low-Angle Fill (7200K, lifts machined pocket & FCG internal shadows)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.76f, 0.86f, 1.00f)
            .intensity(32_000f)
            .direction(0.40f, 0.55f, -0.72f)
            .castShadows(false)
            .build(engine, fillLightEntity)
        scene.addEntity(fillLightEntity)
    }

    fun setIblIntensity(intensity: Float) {
        indirectLight?.intensity = intensity
    }

    fun setIblRotationDegrees(degrees: Float) {
        val rad = Math.toRadians(degrees.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        // Column-major 3x3 Y-axis rotation matrix
        val rotMat3 = floatArrayOf(
            c, 0f, -s,
            0f, 1f, 0f,
            s, 0f, c
        )
        indirectLight?.setRotation(rotMat3)
    }

    fun setKeyLightLux(lux: Float) {
        val lm = engine.lightManager
        val inst = lm.getInstance(keyLightEntity)
        if (inst != 0) {
            lm.setIntensity(inst, lux)
        }
    }

    fun destroy() {
        scene.removeEntity(keyLightEntity)
        scene.removeEntity(rimLightEntity)
        scene.removeEntity(fillLightEntity)
        engine.destroyEntity(keyLightEntity)
        engine.destroyEntity(rimLightEntity)
        engine.destroyEntity(fillLightEntity)
        EntityManager.get().destroy(keyLightEntity)
        EntityManager.get().destroy(rimLightEntity)
        EntityManager.get().destroy(fillLightEntity)

        iblBundle?.let { bundle ->
            bundle.indirectLight?.let { engine.destroyIndirectLight(it) }
            bundle.cubemap?.let { engine.destroyTexture(it) }
        } ?: indirectLight?.let { engine.destroyIndirectLight(it) }

        skyboxBundle?.let { bundle ->
            bundle.skybox?.let { engine.destroySkybox(it) }
            bundle.cubemap?.let { engine.destroyTexture(it) }
        } ?: skybox?.let { engine.destroySkybox(it) }
    }

    private fun readAssetBytes(assets: AssetManager, path: String): ByteBuffer {
        assets.open(path).use { input ->
            val bytes = input.readBytes()
            return ByteBuffer.allocateDirect(bytes.size).apply {
                put(bytes)
                rewind()
            }
        }
    }
}
