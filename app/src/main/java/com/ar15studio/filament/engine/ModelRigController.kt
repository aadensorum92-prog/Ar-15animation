package com.ar15studio.filament.engine

import android.opengl.Matrix
import com.ar15studio.filament.model.PartNodeInfo
import com.google.android.filament.Engine
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Manages a single-source-of-truth glTF 2.0 / .GLB assembly with zero geometry duplication.
 *
 * Capabilities:
 * 1. Embedded Animation Track Scrubbing (preferred for CAD-rigged Blender .glb exports)
 * 2. Rig-Space Node Kinematics Fallback (drives named mechanical nodes if no glTF animation exists)
 * 3. Clean Per-Mesh Cutaway Mode (removes outer shell renderables from the scene instead of clipping planes)
 * 4. Nondestructive Exploded-View Assembly slider
 */
class ModelRigController(
    private val engine: Engine,
    private val scene: Scene
) {
    private var asset: FilamentAsset? = null
    private val baseLocalMatrices = HashMap<Int, FloatArray>()
    private val nodeNames = HashMap<Int, String>()
    private val exteriorEntities = HashSet<Int>()
    private val hiddenEntities = HashSet<Int>()

    // Named mechanical rig entities (auto-discovered from glTF node names)
    private var boltCarrierEntity: Int? = null
    private var boltHeadEntity: Int? = null
    private var camPinEntity: Int? = null
    private var firingPinEntity: Int? = null
    private var hammerEntity: Int? = null
    private var triggerEntity: Int? = null
    private var bufferEntity: Int? = null
    private var dustCoverEntity: Int? = null

    private var hasEmbeddedAnimation: Boolean = false
    private var animationDurationSec: Float = 1.0f
    private var cutawayEnabled: Boolean = false
    private var explodeFactor: Float = 0f

    fun bind(newAsset: FilamentAsset): List<PartNodeInfo> {
        asset = newAsset
        baseLocalMatrices.clear()
        nodeNames.clear()
        exteriorEntities.clear()
        hiddenEntities.clear()
        clearRigHandles()

        val tm = engine.transformManager
        val animator = newAsset.instance?.animator
        hasEmbeddedAnimation = (animator?.animationCount ?: 0) > 0
        animationDurationSec = if (hasEmbeddedAnimation && animator != null) {
            animator.getAnimationDuration(0).coerceAtLeast(0.01f)
        } else {
            1.0f
        }

        // Snapshot rest-pose local matrices & inspect semantic node names
        newAsset.entities.forEach { entity ->
            val rawName = newAsset.getName(entity) ?: "Part_$entity"
            nodeNames[entity] = rawName

            val tInst = tm.getInstance(entity)
            if (tInst != 0) {
                val mat = FloatArray(16)
                tm.getTransform(tInst, mat)
                baseLocalMatrices[entity] = mat
            }

            val lower = rawName.lowercase()
            if (isExteriorShellName(lower)) {
                exteriorEntities.add(entity)
            }
            matchRigNode(entity, lower)
        }

        return snapshotPartsList()
    }

    fun hasEmbeddedAnimation(): Boolean = hasEmbeddedAnimation

    /**
     * Advances the mechanical cycle to normalized progress [0f..1f].
     */
    fun applyCycleProgress(progress: Float) {
        val currentAsset = asset ?: return
        val p = progress.coerceIn(0f, 1f)

        if (hasEmbeddedAnimation) {
            val animator = currentAsset.instance?.animator
            if (animator != null) {
                animator.applyAnimation(0, p * animationDurationSec)
                animator.updateBoneMatrices()
            }
        } else {
            applyProceduralRigKinematics(p)
        }

        if (explodeFactor > 0.001f) {
            applyExplodedOffsets(explodeFactor)
        }
    }

    /**
     * Toggles clean mesh-based cutaway by removing/re-adding outer shell renderables.
     * Eliminates z-fighting and clipping plane artifacts completely.
     */
    fun setCutawayEnabled(enabled: Boolean): List<PartNodeInfo> {
        cutawayEnabled = enabled
        if (asset == null) return emptyList()
        val rm = engine.renderableManager

        exteriorEntities.forEach { entity ->
            if (rm.hasComponent(entity)) {
                if (enabled) {
                    hiddenEntities.add(entity)
                    scene.removeEntity(entity)
                } else {
                    hiddenEntities.remove(entity)
                    scene.addEntity(entity)
                }
            }
        }
        return snapshotPartsList()
    }

    fun togglePartVisibility(entity: Int): List<PartNodeInfo> {
        val rm = engine.renderableManager
        if (!rm.hasComponent(entity)) return snapshotPartsList()

        if (hiddenEntities.contains(entity)) {
            hiddenEntities.remove(entity)
            scene.addEntity(entity)
        } else {
            hiddenEntities.add(entity)
            scene.removeEntity(entity)
        }
        return snapshotPartsList()
    }

    fun setExplodeFactor(factor: Float, currentProgress: Float) {
        explodeFactor = factor.coerceIn(0f, 1f)
        if (!hasEmbeddedAnimation) {
            restoreRestPoses()
        }
        applyCycleProgress(currentProgress)
    }

    private fun restoreRestPoses() {
        val tm = engine.transformManager
        baseLocalMatrices.forEach { (entity, mat) ->
            val inst = tm.getInstance(entity)
            if (inst != 0) {
                tm.setTransform(inst, mat)
            }
        }
    }

    /**
     * Rig-space kinematics fallback when an imported .GLB contains named individual parts
     * without pre-baked Blender keyframe animations.
     */
    private fun applyProceduralRigKinematics(p: Float) {
        restoreRestPoses()

        // Carrier recoil stroke envelope (0..1): moves rearward during Unlock -> Cocking, returns during Feeding
        val recoil = when {
            p < 0.50f -> 0f
            p < 0.85f -> sin(((p - 0.50f) / 0.35f) * PI * 0.5).toFloat()
            else -> sin(((1.0f - p) / 0.15f) * PI * 0.5).toFloat()
        }

        // Bolt rotation (22.5° lockup)
        val boltRotDeg = when {
            p in 0.25f..0.375f -> ((p - 0.25f) / 0.125f) * 22.5f
            p in 0.375f..0.50f -> 22.5f
            p in 0.50f..0.60f -> (1f - (p - 0.50f) / 0.10f) * 22.5f
            else -> 0f
        }

        // Hammer swing angle
        val hammerDeg = when {
            p in 0.38f..0.46f -> ((p - 0.38f) / 0.08f) * 65f // Strikes firing pin
            p in 0.46f..0.80f -> 65f * (1f - ((p - 0.46f) / 0.34f).coerceIn(0f, 1f)) // Cocked back
            else -> 0f
        }

        val strokeMeters = -0.095f * recoil // 95mm AR-15 carrier travel
        boltCarrierEntity?.let { translateLocal(it, strokeMeters, 0f, 0f) }
        bufferEntity?.let { translateLocal(it, strokeMeters, 0f, 0f) }
        camPinEntity?.let { translateLocal(it, strokeMeters * 0.96f, 0f, 0f) }
        firingPinEntity?.let {
            val strike = if (p in 0.43f..0.49f) 0.004f else 0f
            translateLocal(it, strokeMeters + strike, 0f, 0f)
        }
        boltHeadEntity?.let {
            translateAndRotateX(it, strokeMeters * 0.92f, boltRotDeg)
        }
        hammerEntity?.let { rotateLocalZ(it, hammerDeg) }
        triggerEntity?.let {
            val pull = if (p in 0.36f..0.52f) -14f else 0f
            rotateLocalZ(it, pull)
        }
        dustCoverEntity?.let {
            val openDeg = if (p >= 0.48f) 110f else 0f
            rotateLocalX(it, openDeg)
        }
    }

    private fun applyExplodedOffsets(factor: Float) {
        val tm = engine.transformManager
        val currentAsset = asset ?: return
        val half = currentAsset.boundingBox.halfExtent
        val radius = maxOf(half[0], half[1], half[2]).coerceAtLeast(0.15f)

        baseLocalMatrices.forEach { (entity, _) ->
            val name = nodeNames[entity]?.lowercase() ?: return@forEach
            val offsetY = when {
                name.contains("upper") || name.contains("rail") || name.contains("optic") -> 0.28f * radius * factor
                name.contains("lower") || name.contains("grip") || name.contains("mag") -> -0.26f * radius * factor
                else -> 0f
            }
            val offsetZ = when {
                isExteriorShellName(name) -> 0.22f * radius * factor
                else -> 0f
            }
            if (abs(offsetY) > 0.0001f || abs(offsetZ) > 0.0001f) {
                val inst = tm.getInstance(entity)
                if (inst != 0) {
                    val current = FloatArray(16)
                    tm.getTransform(inst, current)
                    val delta = FloatArray(16)
                    Matrix.setIdentityM(delta, 0)
                    Matrix.translateM(delta, 0, 0f, offsetY, offsetZ)
                    val out = FloatArray(16)
                    Matrix.multiplyMM(out, 0, current, 0, delta, 0)
                    tm.setTransform(inst, out)
                }
            }
        }
    }

    private fun translateLocal(entity: Int, dx: Float, dy: Float, dz: Float) {
        val base = baseLocalMatrices[entity] ?: return
        val tm = engine.transformManager
        val inst = tm.getInstance(entity)
        if (inst == 0) return
        val delta = FloatArray(16)
        Matrix.setIdentityM(delta, 0)
        Matrix.translateM(delta, 0, dx, dy, dz)
        val out = FloatArray(16)
        Matrix.multiplyMM(out, 0, base, 0, delta, 0)
        tm.setTransform(inst, out)
    }

    private fun translateAndRotateX(entity: Int, dx: Float, degX: Float) {
        val base = baseLocalMatrices[entity] ?: return
        val tm = engine.transformManager
        val inst = tm.getInstance(entity)
        if (inst == 0) return
        val delta = FloatArray(16)
        Matrix.setIdentityM(delta, 0)
        Matrix.translateM(delta, 0, dx, 0f, 0f)
        Matrix.rotateM(delta, 0, degX, 1f, 0f, 0f)
        val out = FloatArray(16)
        Matrix.multiplyMM(out, 0, base, 0, delta, 0)
        tm.setTransform(inst, out)
    }

    private fun rotateLocalZ(entity: Int, degZ: Float) {
        val base = baseLocalMatrices[entity] ?: return
        val tm = engine.transformManager
        val inst = tm.getInstance(entity)
        if (inst == 0) return
        val delta = FloatArray(16)
        Matrix.setIdentityM(delta, 0)
        Matrix.rotateM(delta, 0, degZ, 0f, 0f, 1f)
        val out = FloatArray(16)
        Matrix.multiplyMM(out, 0, base, 0, delta, 0)
        tm.setTransform(inst, out)
    }

    private fun rotateLocalX(entity: Int, degX: Float) {
        val base = baseLocalMatrices[entity] ?: return
        val tm = engine.transformManager
        val inst = tm.getInstance(entity)
        if (inst == 0) return
        val delta = FloatArray(16)
        Matrix.setIdentityM(delta, 0)
        Matrix.rotateM(delta, 0, degX, 1f, 0f, 0f)
        val out = FloatArray(16)
        Matrix.multiplyMM(out, 0, base, 0, delta, 0)
        tm.setTransform(inst, out)
    }

    private fun isExteriorShellName(lower: String): Boolean {
        val shellKeywords = listOf(
            "upper_receiver", "upper_shell", "upper_cutaway",
            "lower_receiver", "lower_shell", "handguard", "mlok",
            "quad_rail", "receiver_side", "buffer_tube_shell", "mag_body"
        )
        return shellKeywords.any { lower.contains(it) }
    }

    private fun matchRigNode(entity: Int, lower: String) {
        when {
            boltCarrierEntity == null && (lower.contains("bolt_carrier") || lower.contains("bcg")) ->
                boltCarrierEntity = entity
            boltHeadEntity == null && (lower.contains("bolt_head") || lower == "bolt") ->
                boltHeadEntity = entity
            camPinEntity == null && lower.contains("cam_pin") ->
                camPinEntity = entity
            firingPinEntity == null && lower.contains("firing_pin") ->
                firingPinEntity = entity
            hammerEntity == null && lower.contains("hammer") ->
                hammerEntity = entity
            triggerEntity == null && lower.contains("trigger") && !lower.contains("guard") ->
                triggerEntity = entity
            bufferEntity == null && lower.contains("buffer") && !lower.contains("tube") ->
                bufferEntity = entity
            dustCoverEntity == null && (lower.contains("dust_cover") || lower.contains("ejection_port_cover")) ->
                dustCoverEntity = entity
        }
    }

    private fun clearRigHandles() {
        boltCarrierEntity = null
        boltHeadEntity = null
        camPinEntity = null
        firingPinEntity = null
        hammerEntity = null
        triggerEntity = null
        bufferEntity = null
        dustCoverEntity = null
    }

    fun snapshotPartsList(): List<PartNodeInfo> {
        val rm = engine.renderableManager
        return nodeNames.entries
            .filter { rm.hasComponent(it.key) }
            .sortedBy { it.value.lowercase() }
            .map { (entity, name) ->
                PartNodeInfo(
                    entity = entity,
                    name = name,
                    isExteriorShell = exteriorEntities.contains(entity),
                    isVisible = !hiddenEntities.contains(entity)
                )
            }
    }
}
