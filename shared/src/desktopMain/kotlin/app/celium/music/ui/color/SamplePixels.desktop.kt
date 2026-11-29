package app.celium.music.ui.color

import coil3.Image
import coil3.toBitmap

actual fun samplePixels(image: Image, grid: Int): IntArray {
    val bmp = image.toBitmap(grid, grid)
    return IntArray(grid * grid) { i -> bmp.getColor(i % grid, i / grid) }
}
