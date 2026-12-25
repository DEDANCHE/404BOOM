package com.dedanche.sp404companion.desktop

import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit

internal fun usableScreens(): List<Rectangle> {
    val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
    val screens = (listOf(env.defaultScreenDevice) + env.screenDevices).distinct().map { device ->
        val config = device.defaultConfiguration
        val bounds = config.bounds
        val inset = Toolkit.getDefaultToolkit().getScreenInsets(config)
        Rectangle(
            bounds.x + inset.left, bounds.y + inset.top,
            bounds.width - inset.left - inset.right, bounds.height - inset.top - inset.bottom
        )
    }.filter { it.width > 0 && it.height > 0 }
    return screens.ifEmpty { listOf(Rectangle(0, 0, 1280, 800)) }
}

internal fun restoreWindowBounds(saved: Map<String, Any?>, screens: List<Rectangle>): Rectangle {
    val x = saved["x_dp"] as? Int
    val y = saved["y_dp"] as? Int
    val primary = screens.first()
    val target = screens.firstOrNull { x != null && y != null && it.contains(x, y) }
    val screen = target ?: primary
    val width = ((saved["width_dp"] as? Int) ?: 1180).coerceAtLeast(800).coerceAtMost(screen.width)
    val height = ((saved["height_dp"] as? Int) ?: 800).coerceAtLeast(600).coerceAtMost(screen.height)
    return Rectangle(
        if (target == null) screen.x + (screen.width - width) / 2 else x!!.coerceAtMost(screen.x + screen.width - width),
        if (target == null) screen.y + (screen.height - height) / 2 else y!!.coerceAtMost(screen.y + screen.height - height),
        width, height
    )
}
