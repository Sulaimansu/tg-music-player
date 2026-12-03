package org.sulaimansu.tgmusic

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun icon(name: String, path: String, mirror: Boolean = false): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
        .build()

object Ic {
    val Play by lazy { icon("play", "M 8 5v 14l 11 -7z") }
    val Pause by lazy { icon("pause", "M 6 19h 4V 5H 6v 14zM14 5v 14h 4V 5h -4z") }
    val Next by lazy { icon("next", "M 6 18l 8.5 -6L 6 6v 12zM 16 6v 12h 2V 6h -2z") }
    val Prev by lazy { icon("prev", "M 6 6h 2v 12H 6zM9.5 12l 8.5 6V 6z") }
    val Shuffle by lazy {
        icon(
            "shuffle",
            "M 10.59 9.17L 5.41 4 4 5.41l 5.17 5.17 1.42 -1.41zM 14.5 4l 2.04 2.04L 4 18.59 5.41 20 17.96 7.46 20 9.5V 4h -5.5zM14.83 13.41l -1.41 1.41 3.13 3.13L 14.5 20H 20v -5.5l -2.04 2.04 -3.13 -3.13z",
        )
    }
    val Repeat by lazy { icon("repeat", "M 7 7h 10v 3l 4 -4 -4 -4v 3H 5v 6h 2V 7zM17 17H 7v -3l -4 4 4 4v -3h 12v -6h -2v 4z") }
    val RepeatOne by lazy {
        icon(
            "repeat_one",
            "M 7 7h 10v 3l 4 -4 -4 -4v 3H 5v 6h 2V 7zM17 17H 7v -3l -4 4 4 4v -3h 12v -6h -2v 4zM13 15V 9h -1l -2 1v 1h 1.5v 4H 13z",
        )
    }
    val Search by lazy {
        icon(
            "search",
            "M 15.5 14h -.79l -.28 -.27A 6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c 1.61 0 3.09 -.59 4.23 -1.57l .27 .28v .79l 5 4.99L 20.49 19l -4.99 -5zM9.5 14C 7.01 14 5 11.99 5 9.5S 7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
        )
    }
    val Library by lazy { icon("library", "M 12 3v 10.55A 4 4 0 1 0 14 17V 7h 4V 3h -6z") }
    val People by lazy {
        icon(
            "people",
            "M 16 11c 1.66 0 2.99 -1.34 2.99 -3S 17.66 5 16 5c -1.66 0 -3 1.34 -3 3s 1.34 3 3 3zM8 11c 1.66 0 2.99 -1.34 2.99 -3S 9.66 5 8 5C 6.34 5 5 6.34 5 8s 1.34 3 3 3zM8 13c -2.33 0 -7 1.17 -7 3.5V 19h 14v -2.5c 0 -2.33 -4.67 -3.5 -7 -3.5zM16 13c -.29 0 -.62 .02 -.97 .05 1.16 .84 1.97 1.97 1.97 3.45V 19h 6v -2.5c 0 -2.33 -4.67 -3.5 -7 -3.5z",
        )
    }
    val Settings by lazy {
        icon(
            "settings",
            "M 19.14 12.94c .04 -.3 .06 -.61 .06 -.94 0 -.32 -.02 -.64 -.07 -.94l 2.03 -1.58a .49 .49 0 0 0 .12 -.61l -1.92 -3.32a .488 .488 0 0 0 -.59 -.22l -2.39 .96c -.5 -.38 -1.03 -.7 -1.62 -.94l -.36 -2.54a .484 .484 0 0 0 -.48 -.41h -3.84c -.24 0 -.43 .17 -.47 .41l -.36 2.54c -.59 .24 -1.13 .57 -1.62 .94l -2.39 -.96c -.22 -.08 -.47 0 -.59 .22L 2.74 8.87c -.12 .21 -.08 .47 .12 .61l 2.03 1.58c -.05 .3 -.09 .63 -.09 .94s .02 .64 .07 .94l -2.03 1.58a .49 .49 0 0 0 -.12 .61l 1.92 3.32c .12 .22 .37 .29 .59 .22l 2.39 -.96c .5 .38 1.03 .7 1.62 .94l .36 2.54c .05 .24 .24 .41 .48 .41h 3.84c .24 0 .44 -.17 .47 -.41l .36 -2.54c .59 -.24 1.13 -.56 1.62 -.94l 2.39 .96c .22 .08 .47 0 .59 -.22l 1.92 -3.32c .12 -.22 .07 -.47 -.12 -.61l -2.01 -1.58zM 12 15.6c -1.98 0 -3.6 -1.62 -3.6 -3.6s 1.62 -3.6 3.6 -3.6 3.6 1.62 3.6 3.6 -1.62 3.6 -3.6 3.6z",
        )
    }
    val Refresh by lazy {
        icon(
            "refresh",
            "M 17.65 6.35A 7.958 7.958 0 0 0 12 4c -4.42 0 -7.99 3.58 -7.99 8s 3.57 8 7.99 8c 3.73 0 6.84 -2.55 7.73 -6h -2.08A 5.99 5.99 0 0 1 12 18c -3.31 0 -6 -2.69 -6 -6s 2.69 -6 6 -6c 1.66 0 3.14 .69 4.22 1.78L 13 11h 7V 4l -2.35 2.35z",
        )
    }
    val Back by lazy { icon("back", "M 20 11H 7.83l 5.59 -5.59L 12 4l -8 8 8 8 1.41 -1.41L 7.83 13H 20v -2z", true) }
    val Down by lazy { icon("down", "M 7.41 8.59L 12 13.17l 4.59 -4.58L 18 10l -6 6 -6 -6 1.41 -1.41z") }
    val Check by lazy { icon("check", "M 9 16.17L 4.83 12l -1.42 1.41L 9 19 21 7l -1.41 -1.41z") }
    val Download by lazy { icon("download", "M 19 9h -4V 3H 9v 6H 5l 7 7 7 -7zM 5 18v 2h 14v -2H 5z") }
    val Queue by lazy { icon("queue", "M 3 13h 2v -2H 3v 2zM3 17h 2v -2H 3v 2zM3 9h 2V 7H 3v 2zM7 13h 14v -2H 7v 2zM7 17h 14v -2H 7v 2zM 7 7v 2h 14V 7H 7z") }
    val More by lazy { icon("more", "M 12 8c 1.1 0 2 -.9 2 -2s -.9 -2 -2 -2 -2 .9 -2 2 .9 2 2 2zM12 10c -1.1 0 -2 .9 -2 2s .9 2 2 2 2 -.9 2 -2 -.9 -2 -2 -2zM12 16c -1.1 0 -2 .9 -2 2s .9 2 2 2 2 -.9 2 -2 -.9 -2 -2 -2z") }
    val Close by lazy { icon("close", "M 19 6.41L 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z") }
    val Heart by lazy { icon("heart", "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z") }
    val HeartOutline by lazy { icon("heart_outline", "M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zM12.1 18.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z") }
    val Send by lazy { icon("send", "M 2.01 21L 23 12 2.01 3 2 10l 15 2 -15 2z") }
}
