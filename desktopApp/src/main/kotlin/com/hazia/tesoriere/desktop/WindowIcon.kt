package com.hazia.tesoriere.desktop

import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/** The sizes tools/build_icon.py draws, each on its own pixel grid. */
internal val ICON_SIZES = listOf(16, 20, 24, 32, 40, 48, 64, 128, 256)

/**
 * The window's icon (SPEC R16 App icon) at every size Windows asks for. Compose's `Window(icon = …)`
 * hands Windows one image to scale down, which blurs the small ones.
 */
internal fun windowIcons(): List<BufferedImage> = ICON_SIZES.map { size ->
    ImageIO.read(checkNotNull(object {}.javaClass.getResource("/icon/win-$size.png")) { "no window icon at $size px" })
}
