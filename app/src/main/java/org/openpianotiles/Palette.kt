package org.openpianotiles

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class Palette(
    val dark: Boolean, val art: Int,
    val bg: Color,
    val ink: Color,
    val line: Color,
    val muted: Color,
    val border: Color,
    val hot: Color,
    val deep: Color,
    val secondary: Color,
    val secondShade: Color,
    val card: Color,
    val faint: Color,
    val mist: Color,
    val accent: Color
)

val covers = intArrayOf(R.drawable.pic_0, R.drawable.pic_1, R.drawable.pic_2, R.drawable.pic_3,
    R.drawable.pic_4, R.drawable.pic_5, R.drawable.pic_6, R.drawable.pic_7, R.drawable.pic_8,
    R.drawable.echo_name, R.drawable.echo_weather, R.drawable.echo_band, R.drawable.echo_film)
val scenes = listOf("云上琴键", "樱花水岸", "松林木屋", "黄昏车站", "星夜湖畔", "雪境灯塔")
private fun palette(dark: Boolean, art: Int, hex: String): Palette {
    val c = hex.split(' ').map { Color(0xff000000 or it.toLong(16)) }
    return Palette(dark, art, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9], c[10], c[11], c[12])
}

val palettes = listOf(
    palette(false, R.drawable.pic_sky, "f5fcff 192f52 173257 527398 c6e1f5 ffc44a e98727 65e8c4 22b09e e5f5ff b4cbde eefaff 1987cd"),
    palette(false, R.drawable.pic_bloom, "fff6f8 4b2443 3f213b 8b4769 f6cedd ffa1ba e05683 ffe49a efa45f ffe4eb dca7b9 ffe4ef cc356a"),
    palette(false, R.drawable.pic_grove, "f8ffed 193d34 143939 50755c caddbd ffda59 e49c29 9ae592 56b678 dff4d7 aac6a8 e3f7dc 21784a"),
    palette(false, R.drawable.pic_rail, "fff5dc 552640 351f34 915140 efcfaf ff905f dc4b4a ffe7a1 e69e64 ffe5bd d5ab8c fff0da bb4933"),
    palette(false, R.drawable.pic_night_light, "f6f2ff 37235f 231944 6c5893 dccdf2 c295ff 8140eb 79eae7 27b1c3 e9e0ff c2b0de edeaff 7141cc"),
    palette(false, R.drawable.pic_ice, "f3fbff 1e2b51 1e2549 516d9c c7deee 75eeec 28a9ce ffadb2 e56d77 dceefa a8bddf e1faff 3476ae"),
    palette(true, R.drawable.pic_sky_dark, "101c37 edf5ff 10152e a2bee5 30466d ffc44a e98727 65e8c4 22b09e 203353 647fa5 182749 72d4ff"),
    palette(true, R.drawable.pic_bloom_dark, "2c152b ffeaf2 10152e deb1c8 542844 ffa1ba e05683 ffe49a efa45f 48223e 9b637f 331732 ff91b6"),
    palette(true, R.drawable.pic_grove_dark, "0b282b edf5ff 10152e 8fccb7 234648 ffda59 e49c29 9ae592 56b678 133b41 537e75 0d3238 88ebb0"),
    palette(true, R.drawable.pic_rail_dark, "33233e fff2cb 10152e ecb697 69425a ff905f dc4b4a ffe7a1 e69e64 50324b b67d88 362039 ffb565"),
    palette(true, R.drawable.pic_night, "100d2a fff5ff 10152e beaeea 433671 c295ff 8140eb 79eae7 27b1c3 221a46 8772ae 211943 86fafa"),
    palette(true, R.drawable.pic_ice_dark, "14213c edf5ff 10152e a5c4ea 35496f 75eeec 28a9ce ffadb2 e56d77 263a61 688db2 132344 78f5f5"),
)
val LocalPalette = staticCompositionLocalOf { palettes[0] }
