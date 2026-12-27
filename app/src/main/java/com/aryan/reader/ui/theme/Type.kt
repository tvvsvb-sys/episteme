/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.reader.R
import com.aryan.reader.shared.ui.withAppFontFamily

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) = Font(
    R.font.figtree,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** The app's own font, used until the reader picks another. One variable file holds every weight. */
val FigtreeFontFamily = FontFamily(
    figtree(FontWeight.Normal),
    figtree(FontWeight.Medium),
    figtree(FontWeight.SemiBold),
    figtree(FontWeight.Bold),
)

private fun TextStyle.sized(size: Int, weight: FontWeight) =
    copy(fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = weight, letterSpacing = 0.sp)

/** The approved text sizes: 17 titles, 16 headings, 15 body, 14 hints. */
val AppTypography = Typography().withAppFontFamily(FigtreeFontFamily).run {
    copy(
        headlineSmall = headlineSmall.sized(20, FontWeight.SemiBold),
        titleLarge = titleLarge.sized(17, FontWeight.SemiBold),
        titleMedium = titleMedium.sized(16, FontWeight.SemiBold),
        titleSmall = titleSmall.sized(15, FontWeight.SemiBold),
        bodyLarge = bodyLarge.sized(15, FontWeight.Medium),
        bodyMedium = bodyMedium.sized(14, FontWeight.Normal),
        bodySmall = bodySmall.sized(14, FontWeight.Normal),
        labelLarge = labelLarge.sized(15, FontWeight.SemiBold),
        labelMedium = labelMedium.sized(14, FontWeight.SemiBold),
        labelSmall = labelSmall.sized(13, FontWeight.SemiBold),
    )
}

/** The approved corners, so menus, dialogs and sheets follow without styling each one. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp),
)