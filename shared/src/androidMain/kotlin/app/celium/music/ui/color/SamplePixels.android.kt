package app.celium.music.ui.color

import android.graphics.Bitmap
import coil3.Image
import coil3.toBitmap

actual fun samplePixels(image: Image, grid: Int): IntArray {
    var bmp = image.toBitmap(grid, grid)
    // Hardware bitmaps can't be read pixel by pixel; copy to a normal one first.
    if (bmp.config == Bitmap.Config.HARDWARE) bmp = bmp.copy(Bitmap.Config.ARGB_8888, false)
    return IntArray(grid * grid) { i -> bmp.getPixel(i % grid, i / grid) }
}
