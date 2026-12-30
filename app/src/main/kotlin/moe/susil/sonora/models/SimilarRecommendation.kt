// SimilarRecommendation.kt

package moe.susil.sonora.models

import com.mochyy.mochymusic.module.catalog.CatalogItem
import moe.susil.sonora.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<CatalogItem>,
)
