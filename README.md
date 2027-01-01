# 3D Model Viewer

## Setup
Copy the five `.glb` files into `app/src/main/assets/models/`. Open in Android Studio, or push to GitHub
and download the APK from the Actions tab.

## Library
Filament + gltfio: small, fast, and gives direct control of the engine.

## Performance choices
One engine and surface with a viewport per model; rendering only when something changes; 70% render
resolution; no shadows; post-processing off where sRGB swap chains are supported; incremental texture
loading; per-model resources freed on Close.

## Trade-offs and limitations
Portrait only. Boxes stay square and on screen. Animations are not played. Labels are not hidden when
the part is behind the model. Overlays may lag the 3D by a frame while dragging. GLB parsing and GPU
upload can cause a short pause on large models.

## With more time
Texture downscaling / KTX2, shared assets for duplicate models, label occlusion.

## Tested on
TODO: device name, RAM, Android version, measured frame rate.
# Infusory-Task
