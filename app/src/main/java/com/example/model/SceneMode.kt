package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class SceneMode(@StringRes val titleRes: Int) {
    TOP_CURTAIN(R.string.scene_top_curtain),
    CORNERS_HANG(R.string.scene_corners),
    OVER_CUSHION(R.string.scene_cushion),
    FREE_BED(R.string.scene_free_bed),
}
