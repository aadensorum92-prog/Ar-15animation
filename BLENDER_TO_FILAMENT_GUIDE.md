# Hyper-Realistic AR-15 Asset Pipeline (Blender / Substance -> Android Filament)

Why procedural-in-code internals fail when mixed with an external `.glb`: CAD receivers have sub-millimeter tolerances. Trying to overlay code-generated parts inside an arbitrary shell always causes misalignment or clipping.

Instead, this Android app treats your `.glb` as the **Single Source of Truth** and renders it natively via **Google Filament 1.81.2 (Vulkan)** with Filmic HDR tone mapping, Ultra SSAO + Bent Normals, TAA, Contact Shadows, and HDR Softbox IBL.

---

## 1. Naming Your Meshes in Blender (For Instant Cutaway & Rigging)
Keep all internals and exterior panels in ONE unified `.blend` assembly (1 Blender unit = 1 meter, real-world scale):

### Exterior Shell Meshes (Auto-Hidden in Cutaway Mode)
Name outer cutaway panels using any of these prefixes/tokens:
- `upper_receiver` / `upper_cutaway`
- `lower_receiver` / `lower_shell`
- `handguard` / `mlok` / `quad_rail`
- `buffer_tube_shell`
- `mag_body`

### Internal Mechanical Nodes (Auto-Animated if No Embedded Keyframes Exist)
- `bolt_carrier` (or `bcg`)
- `bolt_head` (or `bolt`)
- `cam_pin`
- `firing_pin`
- `hammer`
- `trigger`
- `buffer`
- `dust_cover`

> **Best Quality Tip:** Animate the full 8-stage cycle directly in Blender (keyframes 0–240: Feeding -> Chambering -> Locking -> Firing -> Unlocking -> Extracting -> Ejecting -> Cocking) and export as a single glTF animation track. `ModelRigController` automatically detects embedded animations and scrubs them with frame-accurate bone transforms!

---

## 2. Hyper-Realistic Materials & Textures (Substance Painter / Blender PBR)
Filament renders glTF 2.0 PBR extensions natively on Android Vulkan:
- **Anodized Type III Black / DDC Bronze Receivers**: `Metallic = 0.85–0.92`, `Roughness = 0.28–0.38` with subtle micro-beadblast normal map + subtle `KHR_materials_clearcoat` (`0.15`) for dry-film oil sheen.
- **DLC / Black Nitride Bolt Carrier Group**: `Metallic = 0.95`, `Roughness = 0.16–0.24`, crisp machined edge wear in the Roughness & BaseColor maps.
- **Brushed Stainless Gas Tube / Barrel**: `Metallic = 1.0`, `Roughness = 0.18–0.28`, directional brushed roughness map + `KHR_materials_anisotropy`.
- **Brass 5.56 Casings**: `BaseColor = #D9B05B`, `Metallic = 1.0`, `Roughness = 0.20–0.30`.
- **Textures**: Export 2K or 4K PNGs/WebP, or compress with **KTX2 / UASTC** (`gltf-transform uastc`) so VRAM stays low and loading is instantaneous on Android!

---

## 3. Adding a Real Studio Softbox HDRI (`.ktx`)
1. Grab a clean studio softbox `.hdr` (e.g., Poly Haven `studio_small_09` or `photo_studio_loft_hall`).
2. Run `./scripts/prepare_hdri.sh studio_small_09_4k.hdr` (uses Filament's `cmgen`).
3. It outputs `studio_softbox_ibl.ktx` and `studio_softbox_skybox.ktx` into `app/src/main/assets/envs/`.
4. Re-run the app — metallic specular reflections and machined chamfers will immediately look like a real dark-studio product photograph!

---

## 4. Putting Your `.GLB` in the App
- **Option A (Bundled Auto-Load)**: Drop your exported model at `app/src/main/assets/models/ar15_cutaway.glb`.
- **Option B (On-Device Picker)**: Copy any `.glb` to your Android phone's Downloads folder and tap **Load .GLB** inside the app.
