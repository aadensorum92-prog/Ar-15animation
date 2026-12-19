# Build & Install AR-15 Studio 3D Directly From Your Android Phone (No PC Needed)

This project includes `.github/workflows/build-apk.yml`, which automatically compiles an installable Android APK (`AR15-Studio-3D.apk`) in GitHub's cloud for free.

## Step 1: Create a Private GitHub Repo (in Chrome on Android)
1. Open **github.com/new** in Chrome on your phone (switch to **Desktop site** in Chrome's 3-dot menu if buttons are cramped).
2. Name it `ar15-studio-android`, choose **Private**, check **Add a README file**, and tap **Create repository**.

## Step 2: Upload & Unpack the Zip Using GitHub Codespaces (Free, Runs in Mobile Chrome)
1. On your new repo page, tap the green **<> Code** button → **Codespaces** tab → **Create codespace on main**.
2. Once the browser IDE opens, open the left **Explorer** sidebar, long-press (or right-click) the empty file area → **Upload...** → select `AR15StudioAndroid-v2.zip` from your phone's Downloads.
3. Open the bottom **Terminal** panel and run this one-liner:
   ```bash
   unzip -o AR15StudioAndroid-v2.zip && shopt -s dotglob && mv AR15StudioAndroid/* . && rm -rf AR15StudioAndroid AR15StudioAndroid-v2.zip && git add -A && git commit -m "Initial AR-15 Studio Filament app" && git push
   ```
   *(Optional: if you want your `.glb` baked into the app automatically, also upload it to `app/src/main/assets/models/ar15_cutaway.glb` before `git add -A`. Otherwise you can load any `.glb` from your phone's Downloads inside the app.)*

## Step 3: Download & Install the Compiled `.APK`
1. Go back to your repo on GitHub and tap the **Actions** tab.
2. Tap the **Build AR-15 Studio Android APK** run (takes ~3–4 minutes). You can also trigger a fresh build anytime using the **Run workflow** button.
3. When it turns green, scroll down to **Artifacts** and tap **AR15-Studio-3D-APK** to download the zip onto your phone.
4. Unzip it in your Android **Files** app and tap **`AR15-Studio-3D.apk`** to install (allow *Install unknown apps* for Files/Chrome if Android prompts you).
