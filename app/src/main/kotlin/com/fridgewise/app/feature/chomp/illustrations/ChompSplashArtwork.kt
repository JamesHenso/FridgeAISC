package com.fridgewise.app.feature.chomp.illustrations

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fridgewise.app.feature.chomp.ChompColorPalette
import com.fridgewise.app.feature.chomp.ChompColors

private const val VIEWBOX_WIDTH = 390f
private const val VIEWBOX_HEIGHT = 455f
private const val COUNTERTOP_Y = 412f

/**
 * Editorial kitchen & chef line-art illustration for the FridgeWise auto-splash screen
 * ("Cook smarter not harder"). Drawn natively inside a `390f x 455f` viewBox with cached
 * [Path], [Stroke], and coordinate arrays, reading animated values strictly in the Draw phase.
 */
@Composable
fun ChompKitchenChefIllustration(
    modifier: Modifier = Modifier,
    palette: ChompColorPalette = ChompColors.current,
    chefPopProgressProvider: () -> Float = { 1f },
    whiskSwingDegreesProvider: () -> Float = { 0f },
    sparklePulseProvider: () -> Float = { 1f },
    herbSwayDegreesProvider: () -> Float = { 0f },
    contentDescription: String? = null,
) {
    val paths = remember { KitchenChefPaths() }
    val semanticsModifier =
        if (contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else {
            Modifier
        }

    Canvas(modifier = modifier.then(semanticsModifier)) {
        drawInViewBox(width = VIEWBOX_WIDTH, height = VIEWBOX_HEIGHT) {
            drawBackgroundCabinetry(paths = paths, palette = palette)
            drawLeftKitchenRangeAndPot(paths = paths, palette = palette)
            drawRightShelfAndHangingUtensils(paths = paths, palette = palette)

            // Foreground Chef + Mixing Bowl + Whisk popping smoothly up from behind the counter
            clipRect(left = 0f, top = 0f, right = VIEWBOX_WIDTH, bottom = COUNTERTOP_Y) {
                val pop = chefPopProgressProvider().coerceIn(0f, 1.08f)
                val translateY = (1f - pop) * 54f
                val popScale = (0.90f + 0.10f * pop).coerceAtLeast(0.86f)
                withTransform({
                    translate(left = 0f, top = translateY)
                    scale(
                        scaleX = popScale,
                        scaleY = popScale,
                        pivot = Offset(195f, COUNTERTOP_Y),
                    )
                }) {
                    drawChefAndBowlScene(
                        paths = paths,
                        palette = palette,
                        whiskSwingDegrees = whiskSwingDegreesProvider(),
                    )
                }
            }

            drawCountertopAndProps(
                paths = paths,
                palette = palette,
                herbSwayDegrees = herbSwayDegreesProvider(),
            )

            drawSparkles(
                paths = paths,
                color = palette.sparkleFill,
                sparklePulse = sparklePulseProvider(),
            )
        }
    }
}

private fun DrawScope.drawBackgroundCabinetry(
    paths: KitchenChefPaths,
    palette: ChompColorPalette,
) {
    drawPath(path = paths.subtleCabinetry, color = palette.kitchenSubtleLine, style = paths.subtleStroke)
    drawLine(
        color = palette.kitchenSubtleLine,
        start = Offset(118f, 212f),
        end = Offset(118f, COUNTERTOP_Y),
        strokeWidth = 1.8f,
        cap = StrokeCap.Round,
    )
    // Subtle under-counter cabinet doors & handles anchored near bottom
    drawRoundRect(
        color = palette.kitchenSubtleLine,
        topLeft = Offset(24f, COUNTERTOP_Y + 6f),
        size = Size(88f, 28f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.subtleStroke,
    )
    drawLine(
        color = palette.kitchenSubtleLine,
        start = Offset(56f, COUNTERTOP_Y + 20f),
        end = Offset(80f, COUNTERTOP_Y + 20f),
        strokeWidth = 2.0f,
        cap = StrokeCap.Round,
    )
    drawRoundRect(
        color = palette.kitchenSubtleLine,
        topLeft = Offset(278f, COUNTERTOP_Y + 6f),
        size = Size(88f, 28f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.subtleStroke,
    )
    drawLine(
        color = palette.kitchenSubtleLine,
        start = Offset(310f, COUNTERTOP_Y + 20f),
        end = Offset(334f, COUNTERTOP_Y + 20f),
        strokeWidth = 2.0f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawLeftKitchenRangeAndPot(
    paths: KitchenChefPaths,
    palette: ChompColorPalette,
) {
    val strokeColor = palette.kitchenSceneStroke

    // Range hood + angled chimney
    drawPath(path = paths.rangeHoodChimney, color = palette.kitchenBowlFill)
    drawPath(path = paths.rangeHoodChimney, color = strokeColor, style = paths.mainStroke)
    drawPath(path = paths.rangeHoodBody, color = palette.kitchenBowlFill)
    drawPath(path = paths.rangeHoodBody, color = strokeColor, style = paths.mainStroke)
    drawRoundRect(
        color = palette.kitchenBowlFill,
        topLeft = Offset(18f, 118f),
        size = Size(116f, 14f),
        cornerRadius = CornerRadius(4f, 4f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(18f, 118f),
        size = Size(116f, 14f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.mainStroke,
    )

    // Secondary emerald accent stripes & 2 vent dots on hood
    drawLine(
        color = palette.kitchenAccentStroke,
        start = Offset(44f, 38f),
        end = Offset(88f, 38f),
        strokeWidth = 2.2f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = palette.kitchenAccentStroke,
        start = Offset(30f, 108f),
        end = Offset(100f, 108f),
        strokeWidth = 2.2f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = palette.kitchenAccentStroke, radius = 2.4f, center = Offset(110f, 125f))
    drawCircle(color = palette.kitchenAccentStroke, radius = 2.4f, center = Offset(120f, 125f))

    // Gentle rising steam wisps above pot
    drawPath(path = paths.steamWisps, color = palette.kitchenSteamStroke, style = paths.accentStroke)

    // Pot on stove burner + domed lid
    drawPath(path = paths.potBody, color = palette.kitchenBowlFill)
    drawPath(path = paths.potBody, color = strokeColor, style = paths.mainStroke)
    drawPath(path = paths.potLid, color = palette.kitchenMittFill)
    drawPath(path = paths.potLid, color = strokeColor, style = paths.mainStroke)
    drawCircle(color = palette.kitchenBowlFill, radius = 4f, center = Offset(59f, 198f))
    drawCircle(color = strokeColor, radius = 4f, center = Offset(59f, 198f), style = paths.mediumStroke)
    // Left & right pot handles
    drawLine(
        color = strokeColor,
        start = Offset(21f, 226f),
        end = Offset(30f, 226f),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = strokeColor,
        start = Offset(88f, 226f),
        end = Offset(97f, 226f),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
    )

    // Stove burner platform & 2 stove knobs (o o)
    drawLine(
        color = strokeColor,
        start = Offset(18f, 254f),
        end = Offset(106f, 254f),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
    )
    drawRoundRect(
        color = palette.kitchenBowlFill,
        topLeft = Offset(22f, 258f),
        size = Size(78f, 28f),
        cornerRadius = CornerRadius(4f, 4f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(22f, 258f),
        size = Size(78f, 28f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.mediumStroke,
    )
    drawCircle(color = strokeColor, radius = 5.5f, center = Offset(42f, 272f), style = paths.mediumStroke)
    drawLine(
        color = palette.kitchenAccentStroke,
        start = Offset(42f, 272f),
        end = Offset(45f, 268f),
        strokeWidth = 1.8f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = strokeColor, radius = 5.5f, center = Offset(62f, 272f), style = paths.mediumStroke)
    drawLine(
        color = palette.kitchenAccentStroke,
        start = Offset(62f, 272f),
        end = Offset(65f, 268f),
        strokeWidth = 1.8f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawRightShelfAndHangingUtensils(
    paths: KitchenChefPaths,
    palette: ChompColorPalette,
) {
    val strokeColor = palette.kitchenSceneStroke

    // Floating shelf
    drawRoundRect(
        color = palette.kitchenBowlFill,
        topLeft = Offset(246f, 84f),
        size = Size(128f, 9f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(246f, 84f),
        size = Size(128f, 9f),
        cornerRadius = CornerRadius(3f, 3f),
        style = paths.mainStroke,
    )

    // 1) Olive oil bottle on left of shelf
    drawPath(path = paths.oliveOilBottle, color = palette.kitchenBowlFill)
    drawRoundRect(
        color = palette.kitchenMittFill,
        topLeft = Offset(259f, 54f),
        size = Size(20f, 20f),
        cornerRadius = CornerRadius(2f, 2f),
    )
    drawPath(path = paths.oliveOilBottle, color = strokeColor, style = paths.mediumStroke)
    drawRoundRect(
        color = palette.kitchenAccentStroke,
        topLeft = Offset(265f, 18f),
        size = Size(8f, 5f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
    )

    // 2) Shallow bowl in middle of shelf
    drawPath(path = paths.shelfBowl, color = palette.kitchenBowlFill)
    drawPath(path = paths.shelfBowl, color = strokeColor, style = paths.mediumStroke)
    drawLine(
        color = palette.kitchenAccentStroke,
        start = Offset(296f, 68f),
        end = Offset(326f, 68f),
        strokeWidth = 1.8f,
        cap = StrokeCap.Round,
    )

    // 3) Lidded canister on right of shelf
    drawRoundRect(
        color = palette.kitchenMittFill,
        topLeft = Offset(340f, 48f),
        size = Size(28f, 36f),
        cornerRadius = CornerRadius(4f, 4f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(340f, 48f),
        size = Size(28f, 36f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.mediumStroke,
    )
    drawRoundRect(
        color = palette.kitchenBowlFill,
        topLeft = Offset(338f, 42f),
        size = Size(32f, 7f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(338f, 42f),
        size = Size(32f, 7f),
        cornerRadius = CornerRadius(3f, 3f),
        style = paths.mediumStroke,
    )
    drawCircle(color = strokeColor, radius = 3.2f, center = Offset(354f, 39f))

    // Horizontal hanging rod with 5 hooks
    drawLine(
        color = strokeColor,
        start = Offset(248f, 114f),
        end = Offset(374f, 114f),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = strokeColor, radius = 2.6f, center = Offset(250f, 114f))
    drawCircle(color = strokeColor, radius = 2.6f, center = Offset(372f, 114f))
    drawPath(path = paths.hangingHooks, color = strokeColor, style = paths.mediumStroke)

    // Hook 1 (x = 262): Quilted diamond oven mitt + crosshatch
    drawPath(path = paths.ovenMitt, color = palette.kitchenMittFill)
    drawPath(path = paths.ovenMittCrosshatch, color = palette.kitchenAccentStroke, style = paths.thinStroke)
    drawPath(path = paths.ovenMitt, color = strokeColor, style = paths.mediumStroke)

    // Hook 2 (x = 289): Slotted spatula + 3 vertical slots
    drawLine(
        color = strokeColor,
        start = Offset(289f, 125f),
        end = Offset(289f, 152f),
        strokeWidth = 2.4f,
        cap = StrokeCap.Round,
    )
    drawRoundRect(
        color = palette.kitchenSpatulaFill,
        topLeft = Offset(279f, 152f),
        size = Size(20f, 32f),
        cornerRadius = CornerRadius(4f, 4f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(279f, 152f),
        size = Size(20f, 32f),
        cornerRadius = CornerRadius(4f, 4f),
        style = paths.mediumStroke,
    )
    drawLine(
        color = strokeColor,
        start = Offset(285f, 159f),
        end = Offset(285f, 177f),
        strokeWidth = 1.7f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = strokeColor,
        start = Offset(289f, 159f),
        end = Offset(289f, 177f),
        strokeWidth = 1.7f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = strokeColor,
        start = Offset(293f, 159f),
        end = Offset(293f, 177f),
        strokeWidth = 1.7f,
        cap = StrokeCap.Round,
    )

    // Hook 3 (x = 315): Soup ladle
    drawLine(
        color = strokeColor,
        start = Offset(315f, 125f),
        end = Offset(315f, 168f),
        strokeWidth = 2.4f,
        cap = StrokeCap.Round,
    )
    drawPath(path = paths.soupLadleCup, color = palette.kitchenBowlFill)
    drawPath(path = paths.soupLadleCup, color = strokeColor, style = paths.mediumStroke)

    // Hook 4 (x = 340): Wooden spoon
    drawLine(
        color = strokeColor,
        start = Offset(340f, 125f),
        end = Offset(340f, 156f),
        strokeWidth = 2.4f,
        cap = StrokeCap.Round,
    )
    drawOval(
        color = palette.kitchenMittFill,
        topLeft = Offset(333f, 155f),
        size = Size(14f, 23f),
    )
    drawOval(
        color = strokeColor,
        topLeft = Offset(333f, 155f),
        size = Size(14f, 23f),
        style = paths.mediumStroke,
    )

    // Hook 5 (x = 365): Mini cutting board
    drawPath(path = paths.miniCuttingBoard, color = palette.kitchenBowlFill)
    drawPath(path = paths.miniCuttingBoard, color = strokeColor, style = paths.mediumStroke)
    drawCircle(color = strokeColor, radius = 1.8f, center = Offset(365f, 130f))
}

private fun DrawScope.drawChefAndBowlScene(
    paths: KitchenChefPaths,
    palette: ChompColorPalette,
    whiskSwingDegrees: Float,
) {
    val sceneStroke = palette.kitchenSceneStroke
    val featureInk = palette.chefFeatureInk

    // 1. Unified raglan puffy chef coat + curved sleeves (no closed lines cutting across shoulders)
    drawPath(path = paths.chefCoatBody, color = palette.chefCoatFill)
    drawPath(path = paths.chefCoatSleeveShadows, color = palette.chefCoatShade)
    drawPath(path = paths.chefCoatBody, color = sceneStroke, style = paths.mainStroke)
    // Open inner forearm/elbow crease curves (no closed shoulder border)
    drawPath(path = paths.chefInnerArmCreases, color = sceneStroke, style = paths.mediumStroke)

    // Crisp white V-collar (outlined with dark featureInk so it never washes out over white)
    drawPath(path = paths.chefVCollar, color = palette.chefCoatHighlight)
    drawPath(path = paths.chefVCollar, color = featureInk, style = paths.mediumStroke)

    // Center placket seam + 4 crisp white coat buttons
    drawLine(
        color = palette.chefCoatHighlight,
        start = Offset(195f, 240f),
        end = Offset(195f, 316f),
        strokeWidth = 2.0f,
        cap = StrokeCap.Round,
    )
    for (i in paths.chefButtonYs.indices) {
        val cy = paths.chefButtonYs[i]
        drawCircle(color = palette.chefCoatHighlight, radius = 3.8f, center = Offset(195f, cy))
        drawCircle(
            color = featureInk,
            radius = 3.8f,
            center = Offset(195f, cy),
            style = paths.thinStroke,
        )
    }

    // 2. Neck, ears, hair curls & cheerful face (outlined/drawn in dark featureInk over light chefSkin)
    drawRoundRect(
        color = palette.chefSkin,
        topLeft = Offset(184f, 194f),
        size = Size(22f, 22f),
        cornerRadius = CornerRadius(6f, 6f),
    )
    drawRoundRect(
        color = featureInk,
        topLeft = Offset(184f, 194f),
        size = Size(22f, 22f),
        cornerRadius = CornerRadius(6f, 6f),
        style = paths.mediumStroke,
    )

    // Side ears
    drawOval(color = palette.chefSkin, topLeft = Offset(161f, 166f), size = Size(11f, 16f))
    drawOval(color = featureInk, topLeft = Offset(161f, 166f), size = Size(11f, 16f), style = paths.mediumStroke)
    drawOval(color = palette.chefSkin, topLeft = Offset(218f, 166f), size = Size(11f, 16f))
    drawOval(color = featureInk, topLeft = Offset(218f, 166f), size = Size(11f, 16f), style = paths.mediumStroke)

    // Face
    drawOval(color = palette.chefSkin, topLeft = Offset(167f, 143f), size = Size(56f, 58f))
    drawOval(color = featureInk, topLeft = Offset(167f, 143f), size = Size(56f, 58f), style = paths.mainStroke)

    // Subtle side hair curls under headband
    drawPath(path = paths.chefSideHair, color = featureInk)

    // Subtle cheek warmth ovals
    drawOval(color = palette.chefCheekTint, topLeft = Offset(172f, 177f), size = Size(11f, 6.5f))
    drawOval(color = palette.chefCheekTint, topLeft = Offset(207f, 177f), size = Size(11f, 6.5f))

    // Happy eyebrows, eyes, nose & joyful smile
    drawPath(path = paths.chefFaceFeatures, color = featureInk, style = paths.mediumStroke)
    drawCircle(color = featureInk, radius = 2.6f, center = Offset(183f, 171f))
    drawCircle(color = featureInk, radius = 2.6f, center = Offset(207f, 171f))

    // 3. Tall puffy pleated chef hat (toque) + crisp white headband
    drawPath(path = paths.chefHatToque, color = palette.chefCoatFill)
    drawPath(path = paths.chefHatPleats, color = palette.chefCoatHighlight, style = paths.pleatStroke)
    drawPath(path = paths.chefHatToque, color = sceneStroke, style = paths.mainStroke)
    drawRoundRect(
        color = palette.chefCoatHighlight,
        topLeft = Offset(168f, 129f),
        size = Size(54f, 16f),
        cornerRadius = CornerRadius(5f, 5f),
    )
    drawRoundRect(
        color = featureInk,
        topLeft = Offset(168f, 129f),
        size = Size(54f, 16f),
        cornerRadius = CornerRadius(5f, 5f),
        style = paths.mainStroke,
    )

    // 4. Mixing bowl interior rim (drawn behind whisk)
    drawOval(color = palette.kitchenBowlFill, topLeft = Offset(138f, 314f), size = Size(114f, 24f))
    drawOval(color = palette.kitchenBowlShade, topLeft = Offset(143f, 317f), size = Size(104f, 18f))
    drawOval(color = sceneStroke, topLeft = Offset(138f, 314f), size = Size(114f, 24f), style = paths.mainStroke)

    // 5. Wire whisk oscillating inside the bowl around the chef's right hand grip (216f, 286f)
    withTransform({
        rotate(degrees = whiskSwingDegrees, pivot = Offset(216f, 286f))
    }) {
        drawLine(
            color = sceneStroke,
            start = Offset(222f, 270f),
            end = Offset(208f, 305f),
            strokeWidth = 5.4f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.kitchenBowlFill,
            start = Offset(222f, 270f),
            end = Offset(208f, 305f),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round,
        )
        drawPath(path = paths.whiskLoops, color = sceneStroke, style = paths.mediumStroke)
    }

    // 6. Mixing bowl front ceramic wall (overlaps bottom of whisk loops cleanly)
    drawPath(path = paths.mixingBowlFront, color = palette.kitchenBowlFill)
    drawPath(path = paths.mixingBowlShadeArc, color = palette.kitchenBowlShade)
    drawPath(path = paths.mixingBowlFront, color = sceneStroke, style = paths.mainStroke)

    // 7. Left wrist cuff & hand gripping left rim of mixing bowl seamlessly from left sleeve
    drawPath(path = paths.leftCuff, color = palette.chefCoatHighlight)
    drawPath(path = paths.leftCuff, color = featureInk, style = paths.mediumStroke)
    drawOval(color = palette.chefSkin, topLeft = Offset(133f, 315f), size = Size(17f, 13f))
    drawOval(color = featureInk, topLeft = Offset(133f, 315f), size = Size(17f, 13f), style = paths.mediumStroke)

    // 8. Right wrist cuff & hand gripping whisk handle seamlessly from right sleeve
    drawPath(path = paths.rightCuff, color = palette.chefCoatHighlight)
    drawPath(path = paths.rightCuff, color = featureInk, style = paths.mediumStroke)
    drawOval(color = palette.chefSkin, topLeft = Offset(207f, 278f), size = Size(18f, 15f))
    drawOval(color = featureInk, topLeft = Offset(207f, 278f), size = Size(18f, 15f), style = paths.mediumStroke)
}

private fun DrawScope.drawCountertopAndProps(
    paths: KitchenChefPaths,
    palette: ChompColorPalette,
    herbSwayDegrees: Float,
) {
    val strokeColor = palette.kitchenSceneStroke

    // Crisp countertop baseline
    drawLine(
        color = strokeColor,
        start = Offset(14f, COUNTERTOP_Y),
        end = Offset(376f, COUNTERTOP_Y),
        strokeWidth = 2.8f,
        cap = StrokeCap.Round,
    )

    // Left counter: small ceramic teacup with spoon
    drawLine(
        color = strokeColor,
        start = Offset(38f, 376f),
        end = Offset(43f, 390f),
        strokeWidth = 2.4f,
        cap = StrokeCap.Round,
    )
    drawPath(path = paths.leftTeacup, color = palette.kitchenBowlFill)
    drawPath(path = paths.leftTeacup, color = strokeColor, style = paths.mediumStroke)

    // Left counter: glass jar / container with mint label & lid
    drawRoundRect(
        color = palette.kitchenBowlFill,
        topLeft = Offset(58f, 362f),
        size = Size(42f, 50f),
        cornerRadius = CornerRadius(6f, 6f),
    )
    drawRoundRect(
        color = palette.kitchenMittFill,
        topLeft = Offset(64f, 377f),
        size = Size(30f, 20f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(58f, 362f),
        size = Size(42f, 50f),
        cornerRadius = CornerRadius(6f, 6f),
        style = paths.mediumStroke,
    )
    drawRoundRect(
        color = palette.kitchenSpatulaFill,
        topLeft = Offset(56f, 355f),
        size = Size(46f, 8f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(56f, 355f),
        size = Size(46f, 8f),
        cornerRadius = CornerRadius(3f, 3f),
        style = paths.mediumStroke,
    )

    // Center-right: swaying botanical herb sprig
    withTransform({
        rotate(degrees = herbSwayDegrees, pivot = Offset(245f, 403f))
    }) {
        drawPath(path = paths.herbStem, color = strokeColor, style = paths.mediumStroke)
        drawPath(path = paths.herbLeaves, color = palette.herbLeafFill)
        drawPath(path = paths.herbLeaves, color = strokeColor, style = paths.thinStroke)
    }

    // Center-right: fresh emerald green apple / heirloom tomato with shine & leaf
    drawOval(color = palette.kitchenProduceFill, topLeft = Offset(292f, 381f), size = Size(30f, 31f))
    drawOval(color = strokeColor, topLeft = Offset(292f, 381f), size = Size(30f, 31f), style = paths.mediumStroke)
    drawPath(path = paths.produceHighlight, color = palette.kitchenProduceHighlight, style = paths.mediumStroke)
    drawLine(
        color = strokeColor,
        start = Offset(307f, 381f),
        end = Offset(308.5f, 374f),
        strokeWidth = 2.2f,
        cap = StrokeCap.Round,
    )
    drawPath(path = paths.produceLeaf, color = palette.herbLeafFill)
    drawPath(path = paths.produceLeaf, color = strokeColor, style = paths.thinStroke)

    // Right counter: tall glass pitcher/carafe half-filled with emerald-mint juice
    drawPath(path = paths.pitcherHandle, color = strokeColor, style = paths.mainStroke)
    drawPath(path = paths.pitcherGlass, color = palette.kitchenPitcherGlass)
    drawPath(path = paths.pitcherLiquid, color = palette.kitchenPitcherLiquid)
    drawPath(path = paths.pitcherGlass, color = strokeColor, style = paths.mediumStroke)
    drawLine(
        color = palette.chefCoatHighlight,
        start = Offset(337f, 369f),
        end = Offset(337f, 402f),
        strokeWidth = 2.2f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawSparkles(
    paths: KitchenChefPaths,
    color: Color,
    sparklePulse: Float,
) {
    for (i in paths.sparkleCentersX.indices) {
        val phasePulse = if (i % 2 == 0) sparklePulse else 2f - sparklePulse
        val r = paths.sparkleRadii[i] * phasePulse
        withTransform({
            translate(left = paths.sparkleCentersX[i], top = paths.sparkleCentersY[i])
            scale(scaleX = r, scaleY = r, pivot = Offset.Zero)
        }) {
            drawPath(path = paths.unitSparkle, color = color)
        }
    }
}

private inline fun DrawScope.drawInViewBox(
    width: Float,
    height: Float,
    block: DrawScope.() -> Unit,
) {
    val scale = minOf(size.width / width, size.height / height)
    val dx = (size.width - width * scale) / 2f
    val dy = (size.height - height * scale) / 2f
    withTransform({
        translate(left = dx, top = dy)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        block()
    }
}

private class KitchenChefPaths {
    val mainStroke = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val mediumStroke = Stroke(width = 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val accentStroke = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val pleatStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val subtleStroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thinStroke = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val chefButtonYs = floatArrayOf(250f, 269f, 288f, 307f)
    val sparkleCentersX = floatArrayOf(144f, 32f, 240f, 354f, 34f)
    val sparkleCentersY = floatArrayOf(52f, 158f, 52f, 242f, 332f)
    val sparkleRadii = floatArrayOf(11f, 8.5f, 9.5f, 10.5f, 7.5f)

    val unitSparkle =
        Path().apply {
            moveTo(0f, -1f)
            quadraticTo(0.18f, -0.18f, 1f, 0f)
            quadraticTo(0.18f, 0.18f, 0f, 1f)
            quadraticTo(-0.18f, 0.18f, -1f, 0f)
            quadraticTo(-0.18f, -0.18f, 0f, -1f)
            close()
        }

    val subtleCabinetry =
        Path().apply {
            moveTo(274f, 212f)
            lineTo(368f, 212f)
            lineTo(368f, COUNTERTOP_Y)
            moveTo(274f, 212f)
            lineTo(274f, COUNTERTOP_Y)
            moveTo(274f, 266f)
            lineTo(368f, 266f)
            moveTo(274f, 326f)
            lineTo(368f, 326f)
            moveTo(312f, 240f)
            lineTo(330f, 240f)
            moveTo(312f, 296f)
            lineTo(330f, 296f)
        }

    val rangeHoodChimney =
        Path().apply {
            moveTo(42f, 12f)
            lineTo(90f, 12f)
            lineTo(94f, 64f)
            lineTo(38f, 64f)
            close()
        }

    val rangeHoodBody =
        Path().apply {
            moveTo(38f, 64f)
            lineTo(94f, 64f)
            lineTo(132f, 118f)
            lineTo(20f, 118f)
            close()
        }

    val steamWisps =
        Path().apply {
            moveTo(44f, 190f)
            cubicTo(38f, 174f, 52f, 160f, 45f, 144f)
            moveTo(60f, 186f)
            cubicTo(54f, 168f, 68f, 154f, 61f, 138f)
            moveTo(76f, 190f)
            cubicTo(71f, 176f, 83f, 162f, 78f, 148f)
        }

    val potBody =
        Path().apply {
            moveTo(31f, 216f)
            lineTo(87f, 216f)
            lineTo(85f, 246f)
            quadraticTo(84f, 254f, 75f, 254f)
            lineTo(43f, 254f)
            quadraticTo(34f, 254f, 33f, 246f)
            close()
        }

    val potLid =
        Path().apply {
            moveTo(29f, 216f)
            quadraticTo(32f, 202f, 59f, 202f)
            quadraticTo(86f, 202f, 89f, 216f)
            close()
        }

    val oliveOilBottle =
        Path().apply {
            moveTo(265f, 23f)
            lineTo(273f, 23f)
            lineTo(273f, 42f)
            quadraticTo(281f, 47f, 281f, 56f)
            lineTo(281f, 84f)
            lineTo(257f, 84f)
            lineTo(257f, 56f)
            quadraticTo(257f, 47f, 265f, 42f)
            close()
        }

    val shelfBowl =
        Path().apply {
            moveTo(290f, 62f)
            lineTo(332f, 62f)
            quadraticTo(330f, 84f, 311f, 84f)
            quadraticTo(292f, 84f, 290f, 62f)
            close()
        }

    val hangingHooks =
        Path().apply {
            val xs = floatArrayOf(262f, 289f, 315f, 340f, 365f)
            for (i in xs.indices) {
                val x = xs[i]
                moveTo(x, 114f)
                lineTo(x, 122f)
                quadraticTo(x, 127f, x - 3.5f, 125f)
            }
        }

    val ovenMitt =
        Path().apply {
            moveTo(256f, 126f)
            lineTo(270f, 126f)
            quadraticTo(276f, 126f, 277f, 136f)
            lineTo(277f, 157f)
            quadraticTo(277f, 172f, 263f, 172f)
            quadraticTo(250f, 172f, 250f, 158f)
            lineTo(245f, 156f)
            quadraticTo(240f, 152f, 244f, 147f)
            lineTo(251f, 146f)
            lineTo(251f, 134f)
            quadraticTo(251f, 126f, 256f, 126f)
            close()
        }

    val ovenMittCrosshatch =
        Path().apply {
            moveTo(254f, 136f)
            lineTo(273f, 155f)
            moveTo(252f, 148f)
            lineTo(269f, 165f)
            moveTo(272f, 136f)
            lineTo(253f, 155f)
            moveTo(274f, 147f)
            lineTo(257f, 165f)
        }

    val soupLadleCup =
        Path().apply {
            moveTo(305f, 168f)
            lineTo(325f, 168f)
            quadraticTo(324f, 183f, 315f, 183f)
            quadraticTo(306f, 183f, 305f, 168f)
            close()
        }

    val miniCuttingBoard =
        Path().apply {
            moveTo(361f, 125f)
            lineTo(369f, 125f)
            lineTo(369f, 135f)
            lineTo(372f, 135f)
            quadraticTo(376f, 135f, 376f, 140f)
            lineTo(376f, 169f)
            quadraticTo(376f, 174f, 371f, 174f)
            lineTo(359f, 174f)
            quadraticTo(354f, 174f, 354f, 169f)
            lineTo(354f, 140f)
            quadraticTo(354f, 135f, 358f, 135f)
            lineTo(361f, 135f)
            close()
        }

    val chefHatToque =
        Path().apply {
            moveTo(168f, 129f)
            cubicTo(151f, 123f, 147f, 96f, 163f, 88f)
            cubicTo(161f, 67f, 185f, 59f, 195f, 67f)
            cubicTo(205f, 59f, 229f, 67f, 227f, 88f)
            cubicTo(243f, 96f, 239f, 123f, 222f, 129f)
            close()
        }

    val chefHatPleats =
        Path().apply {
            moveTo(177f, 83f)
            quadraticTo(174f, 103f, 179f, 120f)
            moveTo(195f, 77f)
            lineTo(195f, 121f)
            moveTo(213f, 83f)
            quadraticTo(216f, 103f, 211f, 120f)
        }

    val chefSideHair =
        Path().apply {
            moveTo(167f, 147f)
            quadraticTo(161f, 156f, 166f, 164f)
            quadraticTo(171f, 157f, 173f, 149f)
            close()
            moveTo(223f, 147f)
            quadraticTo(229f, 156f, 224f, 164f)
            quadraticTo(219f, 157f, 217f, 149f)
            close()
        }

    val chefFaceFeatures =
        Path().apply {
            moveTo(176f, 162f)
            quadraticTo(182f, 157f, 188f, 162f)
            moveTo(202f, 162f)
            quadraticTo(208f, 157f, 214f, 162f)
            moveTo(194f, 173f)
            quadraticTo(190f, 180f, 196f, 181f)
            moveTo(186f, 187f)
            quadraticTo(195f, 194f, 204f, 187f)
        }

    // Unified raglan puffy shoulders & continuous coat silhouette down to COUNTERTOP_Y
    val chefCoatBody =
        Path().apply {
            moveTo(116f, COUNTERTOP_Y)
            lineTo(106f, 344f)
            cubicTo(92f, 294f, 104f, 228f, 168f, 212f)
            lineTo(222f, 212f)
            cubicTo(286f, 228f, 298f, 294f, 284f, 344f)
            lineTo(274f, COUNTERTOP_Y)
            close()
        }

    // Subtle soft shading bounded strictly inside each sleeve above the cuffs
    val chefCoatSleeveShadows =
        Path().apply {
            // Left sleeve inner shadow bounded between left inner/outer creases and top edge of leftCuff
            moveTo(138f, 272f)
            quadraticTo(143f, 289f, 140f, 306f)
            lineTo(124f, 314f)
            quadraticTo(118f, 303f, 118f, 294f)
            quadraticTo(128f, 282f, 138f, 272f)
            close()
            // Right sleeve slender inner shadow strictly inside forearm above lower crease
            moveTo(233f, 286f)
            quadraticTo(249f, 292f, 265f, 295f)
            quadraticTo(253f, 303f, 233f, 295f)
            close()
        }

    // Open forearm/elbow fold lines that stop before the shoulders and meet cuff corners cleanly
    val chefInnerArmCreases =
        Path().apply {
            // Left inner elbow crease down to top-right corner of leftCuff, plus upper-left elbow tuck
            moveTo(138f, 272f)
            quadraticTo(143f, 289f, 140f, 306f)
            moveTo(124f, 314f)
            quadraticTo(118f, 303f, 118f, 294f)
            // Right inner elbow creases connecting flush to rightCuff's right corners
            moveTo(255f, 264f)
            quadraticTo(247f, 275f, 233f, 275f)
            moveTo(233f, 295f)
            quadraticTo(253f, 303f, 265f, 295f)
        }

    val chefVCollar =
        Path().apply {
            moveTo(179f, 210f)
            lineTo(195f, 240f)
            lineTo(211f, 210f)
            lineTo(217f, 221f)
            lineTo(195f, 244f)
            lineTo(173f, 221f)
            close()
        }

    val leftCuff =
        Path().apply {
            moveTo(124f, 314f)
            lineTo(140f, 306f)
            lineTo(144f, 316f)
            lineTo(129f, 324f)
            close()
        }

    val rightCuff =
        Path().apply {
            moveTo(222f, 275f)
            lineTo(233f, 275f)
            lineTo(233f, 295f)
            lineTo(222f, 295f)
            close()
        }

    val whiskLoops =
        Path().apply {
            moveTo(208f, 305f)
            cubicTo(186f, 315f, 179f, 338f, 193f, 341f)
            cubicTo(205f, 343f, 210f, 322f, 208f, 305f)
            moveTo(208f, 305f)
            cubicTo(194f, 318f, 190f, 338f, 197f, 341f)
            cubicTo(204f, 343f, 211f, 322f, 208f, 305f)
            moveTo(208f, 305f)
            cubicTo(201f, 318f, 199f, 338f, 204f, 340f)
            cubicTo(212f, 339f, 215f, 319f, 208f, 305f)
            moveTo(208f, 305f)
            lineTo(198f, 339f)
        }

    val mixingBowlFront =
        Path().apply {
            moveTo(138f, 326f)
            quadraticTo(169f, 339f, 195f, 339f)
            quadraticTo(221f, 339f, 252f, 326f)
            cubicTo(250f, 372f, 226f, 392f, 195f, 392f)
            cubicTo(164f, 392f, 140f, 372f, 138f, 326f)
            close()
        }

    val mixingBowlShadeArc =
        Path().apply {
            moveTo(154f, 373f)
            quadraticTo(199f, 390f, 238f, 360f)
            cubicTo(230f, 381f, 213f, 390f, 195f, 390f)
            cubicTo(177f, 390f, 162f, 383f, 154f, 373f)
            close()
        }

    val leftTeacup =
        Path().apply {
            moveTo(24f, 388f)
            lineTo(50f, 388f)
            quadraticTo(49f, 412f, 37f, 412f)
            quadraticTo(25f, 412f, 24f, 388f)
            close()
        }

    val herbStem =
        Path().apply {
            moveTo(243f, 403f)
            quadraticTo(263f, 398f, 285f, 401f)
        }

    val herbLeaves =
        Path().apply {
            moveTo(252f, 401f)
            quadraticTo(248f, 390f, 260f, 391f)
            quadraticTo(261f, 400f, 252f, 401f)
            close()
            moveTo(266f, 399f)
            quadraticTo(265f, 388f, 277f, 390f)
            quadraticTo(276f, 399f, 266f, 399f)
            close()
            moveTo(259f, 401f)
            quadraticTo(256f, 410f, 267f, 409f)
            quadraticTo(267f, 401f, 259f, 401f)
            close()
            moveTo(277f, 400f)
            quadraticTo(282f, 392f, 289f, 398f)
            quadraticTo(285f, 406f, 277f, 400f)
            close()
        }

    val produceHighlight =
        Path().apply {
            moveTo(299f, 390f)
            quadraticTo(298f, 397f, 302f, 402f)
        }

    val produceLeaf =
        Path().apply {
            moveTo(308.5f, 377f)
            quadraticTo(315.5f, 371f, 320.5f, 377f)
            quadraticTo(314.5f, 382f, 308.5f, 377f)
            close()
        }

    val pitcherHandle =
        Path().apply {
            moveTo(360f, 366f)
            cubicTo(374f, 366f, 374f, 396f, 361f, 396f)
        }

    val pitcherGlass =
        Path().apply {
            moveTo(328f, 353f)
            lineTo(359f, 353f)
            lineTo(362f, 406f)
            quadraticTo(362f, 412f, 355f, 412f)
            lineTo(336f, 412f)
            quadraticTo(330f, 412f, 330f, 406f)
            lineTo(332f, 363f)
            close()
        }

    val pitcherLiquid =
        Path().apply {
            moveTo(332f, 383f)
            quadraticTo(340f, 379f, 347f, 383f)
            quadraticTo(354f, 387f, 360f, 383f)
            lineTo(362f, 406f)
            quadraticTo(362f, 412f, 355f, 412f)
            lineTo(336f, 412f)
            quadraticTo(330f, 412f, 330f, 406f)
            close()
        }
}
