/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.core.designsystem.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The single source of icons for Auralis. Feature modules use these instead of Icons.* directly. */
object AuralisIcons {
    val Home: ImageVector = Icons.Rounded.Home
    val Search: ImageVector = Icons.Rounded.Search
    val Library: ImageVector = Icons.AutoMirrored.Rounded.List
    val Settings: ImageVector = Icons.Rounded.Settings
    val Play: ImageVector = Icons.Rounded.PlayArrow
    val Close: ImageVector = Icons.Rounded.Close
    val Back: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack
    val Forward: ImageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight
    val Retry: ImageVector = Icons.Rounded.Refresh
    val Collapse: ImageVector = Icons.Rounded.KeyboardArrowDown

    /** Liked is shown by shape, never by colour (spec 8.2.1): filled when liked, outline when not. */
    val Liked: ImageVector = Icons.Rounded.Favorite
    val NotLiked: ImageVector = Icons.Rounded.FavoriteBorder

    val Share: ImageVector = Icons.Rounded.Share

    /** Two chain links, for copying a link. Not in material-icons-core, so it is drawn here. */
    val Link: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Link",
            pathData = "M17,7h-3c-0.55,0 -1,0.45 -1,1s0.45,1 1,1h3c1.65,0 3,1.35 3,3s-1.35,3 -3,3h-3c-0.55,0 -1,0.45 -1,1" +
                "s0.45,1 1,1h3c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5zM8,12c0,0.55 0.45,1 1,1h6c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H9" +
                "c-0.55,0 -1,0.45 -1,1zM10,15H7c-1.65,0 -3,-1.35 -3,-3s1.35,-3 3,-3h3c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7" +
                "c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h3c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1z",
        )
    }

    /** Save to the library, and saved. */
    val Add: ImageVector = Icons.Rounded.Add
    val Saved: ImageVector = Icons.Rounded.Check

    /** Lines of text of different lengths, for lyrics. Not in material-icons-core, so it is drawn here. */
    val Lyrics: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Lyrics",
            pathData = "M5,5h14a1,1 0,0 1,0 2h-14a1,1 0,0 1,0 -2z" +
                "M5,9.5h9a1,1 0,0 1,0 2h-9a1,1 0,0 1,0 -2z" +
                "M5,14h12a1,1 0,0 1,0 2h-12a1,1 0,0 1,0 -2z" +
                "M5,18.5h6a1,1 0,0 1,0 2h-6a1,1 0,0 1,0 -2z",
        )
    }

    /** Corners pointing out: open something full screen. */
    val Expand: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Expand",
            pathData = "M7,14H5v5h5v-2H7v-3zM5,10h2V7h3V5H5v5zM17,17h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z",
        )
    }

    /** Corners pointing in: leave full screen. */
    val Shrink: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Shrink",
            pathData = "M5,16h3v3h2v-5H5v2zM8,8H5v2h5V5H8v3zM14,19h2v-3h3v-2h-5v5zM16,8V5h-2v5h5V8h-3z",
        )
    }

    /** Arrow into a tray. Not in material-icons-core, so it is drawn here. */
    val Download: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Download",
            pathData = "M16.59,9H15V4c0,-0.55 -0.45,-1 -1,-1h-4c-0.55,0 -1,0.45 -1,1v5H7.41c-0.89,0 -1.34,1.08 -0.71,1.71" +
                "l4.59,4.59c0.39,0.39 1.02,0.39 1.41,0l4.59,-4.59c0.63,-0.63 0.19,-1.71 -0.7,-1.71z" +
                "M5,19c0,0.55 0.45,1 1,1h12c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H6c-0.55,0 -1,0.45 -1,1z",
        )
    }

    /** Two rounded bars. Not in material-icons-core, so it is drawn here. */
    val Pause: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Pause",
            pathData = "M8,19c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2v10c0,1.1 0.9,2 2,2z" +
                "M14,7v10c0,1.1 0.9,2 2,2s2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2z",
        )
    }

    /** Mirror of [SkipNext]. */
    val SkipPrevious: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.SkipPrevious",
            pathData = "M7,6c0.55,0 1,0.45 1,1v10c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1V7c0,-0.55 0.45,-1 1,-1z" +
                "M10.66,12.82l5.77,4.07c0.66,0.47 1.58,-0.01 1.58,-0.82V7.93c0,-0.81 -0.91,-1.28 -1.58,-0.82l-5.77,4.07" +
                "c-0.57,0.4 -0.57,1.24 0,1.64z",
        )
    }

    val Shuffle: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Shuffle",
            pathData = "M10.59,9.17L6.12,4.7c-0.39,-0.39 -1.02,-0.39 -1.41,0 -0.39,0.39 -0.39,1.02 0,1.41l4.46,4.46 1.42,-1.4z" +
                "M15.35,4.85l1.19,1.19L4.7,17.88c-0.39,0.39 -0.39,1.02 0,1.41 0.39,0.39 1.02,0.39 1.41,0L17.96,7.46l1.19,1.19" +
                "c0.31,0.31 0.85,0.09 0.85,-0.36V4.5c0,-0.28 -0.22,-0.5 -0.5,-0.5h-3.79c-0.45,0 -0.67,0.54 -0.36,0.85z" +
                "M14.83,13.41l-1.41,1.41 3.13,3.13 -1.2,1.2c-0.31,0.31 -0.09,0.85 0.36,0.85h3.79c0.28,0 0.5,-0.22 0.5,-0.5" +
                "v-3.79c0,-0.45 -0.54,-0.67 -0.85,-0.35l-1.19,1.19 -3.13,-3.14z",
        )
    }

    val Repeat: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Repeat",
            pathData = "M7,7h10v1.79c0,0.45 0.54,0.67 0.85,0.35l2.79,-2.79c0.2,-0.2 0.2,-0.51 0,-0.71l-2.79,-2.79" +
                "c-0.31,-0.31 -0.85,-0.09 -0.85,0.36V5H6c-0.55,0 -1,0.45 -1,1v4c0,0.55 0.45,1 1,1s1,-0.45 1,-1V7z" +
                "M17,17H7v-1.79c0,-0.45 -0.54,-0.67 -0.85,-0.35l-2.79,2.79c-0.2,0.2 -0.2,0.51 0,0.71l2.79,2.79" +
                "c0.31,0.31 0.85,0.09 0.85,-0.36V19h11c0.55,0 1,-0.45 1,-1v-4c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1v3z",
        )
    }

    val RepeatOne: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.RepeatOne",
            pathData = "M7,7h10v1.79c0,0.45 0.54,0.67 0.85,0.35l2.79,-2.79c0.2,-0.2 0.2,-0.51 0,-0.71l-2.79,-2.79" +
                "c-0.31,-0.31 -0.85,-0.09 -0.85,0.36V5H6c-0.55,0 -1,0.45 -1,1v4c0,0.55 0.45,1 1,1s1,-0.45 1,-1V7z" +
                "M17,17H7v-1.79c0,-0.45 -0.54,-0.67 -0.85,-0.35l-2.79,2.79c-0.2,0.2 -0.2,0.51 0,0.71l2.79,2.79" +
                "c0.31,0.31 0.85,0.09 0.85,-0.36V19h11c0.55,0 1,-0.45 1,-1v-4c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1v3z" +
                "M13,14.25V9.81c0,-0.45 -0.36,-0.81 -0.81,-0.81 -0.13,0 -0.25,0.03 -0.36,0.09l-1.42,0.71" +
                "c-0.25,0.12 -0.41,0.38 -0.41,0.66 0,0.41 0.33,0.74 0.74,0.74h0.76v3.05c0,0.41 0.34,0.75 0.75,0.75s0.75,-0.34 0.75,-0.75z",
        )
    }

    /** Rounded triangle and bar. Not in material-icons-core, so it is drawn here. */
    val SkipNext: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.SkipNext",
            pathData = "M7.58,16.89l5.77,-4.07c0.56,-0.4 0.56,-1.24 0,-1.63L7.58,7.11" +
                "C6.91,6.65 6,7.12 6,7.93v8.14c0,0.81 0.91,1.28 1.58,0.82z" +
                "M16,7v10c0,0.55 0.45,1 1,1s1,-0.45 1,-1V7c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1z",
        )
    }

    val Camera: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Camera",
            pathData = "M9,3L7.17,5H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2h-3.17L15,3H9z" +
                "M12,17.5c-2.49,0 -4.5,-2.01 -4.5,-4.5s2.01,-4.5 4.5,-4.5 4.5,2.01 4.5,4.5 -2.01,4.5 -4.5,4.5z" +
                "M12,10.5c-1.38,0 -2.5,1.12 -2.5,2.5s1.12,2.5 2.5,2.5 2.5,-1.12 2.5,-2.5 -1.12,-2.5 -2.5,-2.5z",
        )
    }

    val FlipCamera: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.FlipCamera",
            pathData = "M20,5h-3.17L15,3H9L7.17,5H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2z" +
                "M12,18c-2.76,0 -5,-2.24 -5,-5H5l2.5,-2.5L10,13H8c0,2.21 1.79,4 4,4 0.58,0 1.13,-0.13 1.62,-0.35l0.74,0.74" +
                "C13.65,17.78 12.85,18 12,18z" +
                "M16.5,15.5L14,13h2c0,-2.21 -1.79,-4 -4,-4 -0.58,0 -1.13,0.13 -1.62,0.35l-0.74,-0.74C10.35,8.22 11.15,8 12,8" +
                "c2.76,0 5,2.24 5,5h2l-2.5,2.5z",
        )
    }

    val PhotoLibrary: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.PhotoLibrary",
            pathData = "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2z" +
                "M8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z",
        )
    }

    val Album: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Album",
            pathData = "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
                "M12,16.5c-2.49,0 -4.5,-2.01 -4.5,-4.5S9.51,7.5 12,7.5s4.5,2.01 4.5,4.5 -2.01,4.5 -4.5,4.5z" +
                "M12,11c-0.55,0 -1,0.45 -1,1s0.45,1 1,1 1,-0.45 1,-1 -0.45,-1 -1,-1z",
        )
    }

    val Flame: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Flame",
            pathData = "M13.5,0.67s0.74,2.65 0.74,4.8c0,2.06 -1.35,3.73 -3.41,3.73 -2.07,0 -3.63,-1.67 -3.63,-3.73l0.03,-0.36" +
                "C5.21,7.51 4,10.62 4,14c0,4.42 3.58,8 8,8s8,-3.58 8,-8C20,8.61 17.41,3.8 13.5,0.67z" +
                "M11.71,19c-1.78,0 -3.22,-1.4 -3.22,-3.14 0,-1.62 1.05,-2.76 2.81,-3.12 1.77,-0.36 3.6,-1.21 4.62,-2.58" +
                " 0.39,1.29 0.59,2.65 0.59,4.04 0,2.65 -2.15,4.8 -4.8,4.8z",
        )
    }

    val Speaker: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Speaker",
            pathData = "M3,9v6h4l5,5V4L7,9H3z" +
                "M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02z" +
                "M14,3.23v2.06c2.89,0.86 5,3.54 5,6.71s-2.11,5.85 -5,6.71v2.06c4.01,-0.91 7,-4.49 7,-8.77s-2.99,-7.86 -7,-8.77z",
        )
    }

    val Headphones: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.Headphones",
            pathData = "M12,3c-4.97,0 -9,4.03 -9,9v7c0,1.1 0.9,2 2,2h4v-8H5v-1c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v1h-4v8h4c1.1,0 2,-0.9 2,-2v-7" +
                "c0,-4.97 -4.03,-9 -9,-9z",
        )
    }

    val BluetoothAudio: ImageVector by lazy {
        roundedIcon(
            name = "Auralis.BluetoothAudio",
            pathData = "M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29 4.3,-4.29z" +
                "M13,5.83l1.88,1.88L13,9.59V5.83zM14.88,16.29L13,18.17v-3.76l1.88,1.88z",
        )
    }
}

private fun roundedIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(pathData).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
