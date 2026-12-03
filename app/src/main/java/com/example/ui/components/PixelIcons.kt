package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/**
 * Hand-crafted retro Nintendo (NES / Game Boy / SNES) style pixel-art icon pack.
 * Every glyph is rendered on an exact integer-snapped pixel grid for razor-sharp edges.
 */
@Composable
fun PixelSprite(
    grid: List<String>,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(modifier = semanticsModifier.size(size)) {
        val rows = grid.size
        val cols = grid.maxOfOrNull { it.length } ?: return@Canvas
        if (rows == 0 || cols == 0) return@Canvas

        val cellSize = minOf(this.size.width / cols, this.size.height / rows)
        val totalW = cellSize * cols
        val totalH = cellSize * rows
        val originX = (this.size.width - totalW) / 2f
        val originY = (this.size.height - totalH) / 2f
        // Slight overlap (0.5px) prevents hairline anti-alias seams between adjacent pixels
        val drawSize = cellSize + 0.6f

        for (r in 0 until rows) {
            val row = grid[r]
            for (c in row.indices) {
                if (row[c] == '#') {
                    drawRect(
                        color = tint,
                        topLeft = Offset(
                            floor(originX + c * cellSize),
                            floor(originY + r * cellSize),
                        ),
                        size = Size(drawSize, drawSize),
                    )
                }
            }
        }
    }
}

object NintendoPixelIcons {
    // 16x16 Filled Microphone (Active / Locked)
    val MicFilled = listOf(
        "......####......",
        ".....######.....",
        "....########....",
        "....########....",
        "....########....",
        "....########....",
        "....########....",
        "....########....",
        "..#.########.#..",
        "..#..######..#..",
        "..##..####..##..",
        "...###....###...",
        "....########....",
        ".......##.......",
        ".......##.......",
        "....########....",
    )

    // 16x16 Outlined Microphone (Idle / Off)
    val MicOutline = listOf(
        "......####......",
        ".....##..##.....",
        "....##....##....",
        "....##....##....",
        "....##....##....",
        "....##....##....",
        "....##....##....",
        "....##....##....",
        "..#.##....##.#..",
        "..#..##..##..#..",
        "..##..####..##..",
        "...###....###...",
        "....########....",
        ".......##.......",
        ".......##.......",
        "....########....",
    )

    // 16x16 Retro Wired Headphones / IEM
    val Headphones = listOf(
        ".....######.....",
        "...###....###...",
        "..##........##..",
        ".##..........##.",
        ".#............#.",
        ".#............#.",
        ".#............#.",
        ".###........###.",
        ".####......####.",
        ".####......####.",
        ".####......####.",
        ".####......####.",
        ".####......####.",
        "..###......###..",
        "................",
        "................",
    )

    // 16x16 Retro Bluetooth Rune
    val Bluetooth = listOf(
        ".......##.......",
        ".......###......",
        ".......####.....",
        "...#...##.##....",
        "..###..##..##...",
        "...###.##.##....",
        "....######......",
        ".....####.......",
        ".....####.......",
        "....######......",
        "...###.##.##....",
        "..###..##..##...",
        "...#...##.##....",
        ".......####.....",
        ".......###......",
        ".......##.......",
    )

    // 16x16 Retro USB Plug / Cartridge Connector
    val Usb = listOf(
        ".......##.......",
        "......####......",
        ".....######.....",
        ".......##.......",
        "...#...##.......",
        "..###..##..###..",
        "...#...##..###..",
        "...#...##...#...",
        "....#..##..#....",
        ".....######.....",
        ".......##.......",
        ".......##.......",
        "......####......",
        ".....######.....",
        "......####......",
        ".......##.......",
    )

    // 16x16 Retro Speaker + Pixel Sound Waves
    val Speaker = listOf(
        "................",
        ".......##.......",
        "......###....#..",
        ".....####.....#.",
        "..#######..#...#",
        "..#######...#..#",
        "..#######...#..#",
        "..#######...#..#",
        "..#######...#..#",
        "..#######...#..#",
        "..#######..#...#",
        ".....####.....#.",
        "......###....#..",
        ".......##.......",
        "................",
        "................",
    )

    // 16x16 Retro Phone Earpiece
    val Earpiece = listOf(
        "....########....",
        "...##......##...",
        "...#..####..#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#........#...",
        "...#...##...#...",
        "...##......##...",
        "....########....",
        "................",
    )

    // 12x12 Classic Game Padlock (Closed)
    val LockClosed = listOf(
        "...######...",
        "..##....##..",
        "..##....##..",
        "..##....##..",
        ".##########.",
        ".##########.",
        ".####..####.",
        ".####..####.",
        ".#####.####.",
        ".##########.",
        ".##########.",
        "............",
    )

    // 12x12 Classic Game Padlock (Open)
    val LockOpen = listOf(
        "...######...",
        "..##....##..",
        "..##........",
        "..##........",
        ".##########.",
        ".##......##.",
        ".##..##..##.",
        ".##..##..##.",
        ".##......##.",
        ".##########.",
        "............",
        "............",
    )

    // 12x12 Shizuku Lightning Bolt
    val Bolt = listOf(
        "......###...",
        ".....###....",
        "....###.....",
        "...###......",
        "..########..",
        "..########..",
        "......###...",
        ".....###....",
        "....###.....",
        "...###......",
        "..###.......",
        "............",
    )

    // 12x12 Standard Hardware Sliders
    val Sliders = listOf(
        "............",
        ".##..######.",
        ".##..######.",
        "............",
        ".######..##.",
        ".######..##.",
        "............",
        ".###..#####.",
        ".###..#####.",
        "............",
        "............",
        "............",
    )

    // 12x12 Setup Exclamation Warning Diamond
    val Alert = listOf(
        ".....##.....",
        "....####....",
        "...######...",
        "..###..###..",
        ".####..####.",
        "#####..#####",
        "#####..#####",
        ".##########.",
        "..###..###..",
        "...######...",
        "....####....",
        ".....##.....",
    )

    // 12x12 Pixel Bell (Notifications)
    val Bell = listOf(
        ".....##.....",
        "...######...",
        "..########..",
        "..########..",
        "..########..",
        "..########..",
        ".##########.",
        "############",
        "############",
        "....####....",
        ".....##.....",
        "............",
    )

    // 12x12 Pixel Checkmark
    val Check = listOf(
        "............",
        "..........##",
        ".........###",
        "........###.",
        ".......###..",
        ".##...###...",
        ".###.###....",
        "..#####.....",
        "...###......",
        "....#.......",
        "............",
        "............",
    )

    // 12x12 Pixel Close X
    val Close = listOf(
        "............",
        ".##......##.",
        ".###....###.",
        "..###..###..",
        "...######...",
        "....####....",
        "....####....",
        "...######...",
        "..###..###..",
        ".###....###.",
        ".##......##.",
        "............",
    )

    // 12x12 Pixel Refresh Loop
    val Refresh = listOf(
        "...######...",
        "..##....##..",
        ".##......##.",
        ".##....####.",
        ".##......##.",
        "............",
        ".##......##.",
        ".####....##.",
        ".##......##.",
        "..##....##..",
        "...######...",
        "............",
    )

    // 11x7 Pixel Up Chevron (Swipe Up affordance)
    val ChevronUp = listOf(
        ".....#.....",
        "....###....",
        "...##.##...",
        "..##...##..",
        ".##.....##.",
        "##.......##",
        "...........",
    )

    // 11x7 Pixel Down Chevron (Swipe Down affordance)
    val ChevronDown = listOf(
        "...........",
        "##.......##",
        ".##.....##.",
        "..##...##..",
        "...##.##...",
        "....###....",
        ".....#.....",
    )
}
