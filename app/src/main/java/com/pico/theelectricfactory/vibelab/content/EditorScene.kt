package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The packed Spatial Editor scene, in `src/main/assets/`. */
internal const val SCENE_BUNDLE = "editor-asset.bundle"

/** The scene's name in that bundle: its `runtimeSceneKey` in `editor-asset.scenes.json`. */
internal const val SCENE_NAME = "Scenes/MyScene"

/**
 * Loads the scene authored in the Spatial Editor project in `editor-asset/`.
 *
 * The bundle is packed by hand and kept in `src/main/assets/`: the build does not pack it, so pack it
 * again after editing the scene. Load off the main thread, and close the bundle straight after — the
 * [Entity] outlives the handle.
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}
