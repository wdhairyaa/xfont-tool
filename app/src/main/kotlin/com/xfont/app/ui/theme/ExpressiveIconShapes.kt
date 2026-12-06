package com.xfont.app.ui.theme

import android.graphics.Matrix
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import kotlin.random.Random

/**
 * Official Material 3 Expressive icon background shapes powered by `androidx.graphics.shapes`.
 * All polygons are mathematically normalized to [0, 1] x [0, 1] with smooth cubic-Bezier
 * corner rounding and generous inner radii so foreground icons never clip or collide.
 */
object ExpressiveIconShapes {

    class RoundedPolygonShape(private val polygon: RoundedPolygon) : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density
        ): Outline {
            val androidPath = polygon.toPath()
            val matrix = Matrix().apply {
                setScale(size.width, size.height)
            }
            androidPath.transform(matrix)
            return Outline.Generic(androidPath.asComposePath())
        }
    }

    private val smoothCorner = CornerRounding(radius = 0.30f, smoothing = 0.75f)

    val shapes: List<Shape> = listOf(
        // Circle
        RoundedPolygonShape(
            RoundedPolygon.circle(numVertices = 12).normalized()
        ),
        // Squircle (M3E Square)
        RoundedPolygonShape(
            RoundedPolygon.rectangle(
                width = 1f,
                height = 1f,
                rounding = CornerRounding(radius = 0.34f, smoothing = 0.80f)
            ).normalized()
        ),
        // Soft Arch (large top curve, gentle bottom corners)
        RoundedPolygonShape(
            RoundedPolygon(
                vertices = floatArrayOf(
                    -1f, -1f,
                    1f, -1f,
                    1f, 1f,
                    -1f, 1f
                ),
                perVertexRounding = listOf(
                    CornerRounding(radius = 0.90f, smoothing = 0.80f),
                    CornerRounding(radius = 0.90f, smoothing = 0.80f),
                    CornerRounding(radius = 0.32f, smoothing = 0.60f),
                    CornerRounding(radius = 0.32f, smoothing = 0.60f)
                )
            ).normalized()
        ),
        // Slanted Squircle
        RoundedPolygonShape(
            RoundedPolygon(
                vertices = floatArrayOf(
                    -0.82f, -1f,
                    1f, -1f,
                    0.82f, 1f,
                    -1f, 1f
                ),
                rounding = CornerRounding(radius = 0.38f, smoothing = 0.75f)
            ).normalized()
        ),
        // Pentagon
        RoundedPolygonShape(
            RoundedPolygon(
                numVertices = 5,
                rounding = CornerRounding(radius = 0.32f, smoothing = 0.75f)
            ).normalized()
        ),
        // Soft Hexagon (Gem)
        RoundedPolygonShape(
            RoundedPolygon(
                numVertices = 6,
                rounding = CornerRounding(radius = 0.30f, smoothing = 0.75f)
            ).normalized()
        ),
        // Soft Octagon (Puffy)
        RoundedPolygonShape(
            RoundedPolygon(
                numVertices = 8,
                rounding = smoothCorner
            ).normalized()
        ),
        // Clover 4-Leaf
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 4,
                innerRadius = 0.74f,
                rounding = CornerRounding(radius = 0.36f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.28f, smoothing = 0.80f)
            ).normalized()
        ),
        // Clover 8-Leaf
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 8,
                innerRadius = 0.82f,
                rounding = CornerRounding(radius = 0.28f, smoothing = 0.80f),
                innerRounding = CornerRounding(radius = 0.22f, smoothing = 0.75f)
            ).normalized()
        ),
        // Cookie 4-Sided
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 4,
                innerRadius = 0.82f,
                rounding = CornerRounding(radius = 0.42f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.30f, smoothing = 0.80f)
            ).normalized()
        ),
        // Flower 5-Petal
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 5,
                innerRadius = 0.78f,
                rounding = CornerRounding(radius = 0.36f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.24f, smoothing = 0.75f)
            ).normalized()
        ),
        // Cookie 6-Sided (Shelfie)
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 6,
                innerRadius = 0.82f,
                rounding = CornerRounding(radius = 0.34f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.26f, smoothing = 0.80f)
            ).normalized()
        ),
        // Cookie 7-Sided
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 7,
                innerRadius = 0.84f,
                rounding = CornerRounding(radius = 0.30f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.24f, smoothing = 0.80f)
            ).normalized()
        ),
        // Sunny 8-Point
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 8,
                innerRadius = 0.80f,
                rounding = CornerRounding(radius = 0.22f, smoothing = 0.70f),
                innerRounding = CornerRounding(radius = 0.20f, smoothing = 0.70f)
            ).normalized()
        ),
        // Cookie 9-Sided (Sherwood)
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 9,
                innerRadius = 0.86f,
                rounding = CornerRounding(radius = 0.28f, smoothing = 0.85f),
                innerRounding = CornerRounding(radius = 0.22f, smoothing = 0.80f)
            ).normalized()
        ),
        // Soft Burst 12-Sided (Cookie 12)
        RoundedPolygonShape(
            RoundedPolygon.star(
                numVerticesPerRadius = 12,
                innerRadius = 0.88f,
                rounding = CornerRounding(radius = 0.24f, smoothing = 0.80f),
                innerRounding = CornerRounding(radius = 0.20f, smoothing = 0.80f)
            ).normalized()
        )
    )

    /**
     * Returns a deterministic shape for [itemKey] within a specific folder visit [visitSeed].
     * Remains identical while scrolling inside the folder or returning from preview,
     * and refreshes only when navigating out of and back into the folder.
     */
    fun shapeFor(itemKey: String, visitSeed: Int): Shape {
        val seed = (visitSeed.toLong() * 1000003L) xor itemKey.hashCode().toLong()
        val index = Random(seed).nextInt(shapes.size)
        return shapes[index]
    }
}
