package app.cinekano

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cinekano.core.Models.Anime

private const val SPALTEN = 5

// Use the page's vertical lazy list so filters, headings and pagination scroll together.
internal fun LazyListScope.TitelRaster(eintraege: List<Anime>, m: PhoneModel) {
    val selection = m.titleSelection("grid")
    val columns = if (isTvDevice(m.app) || m.app.resources.configuration.screenWidthDp >= 600) SPALTEN else 3
    val rows = (eintraege.size + columns - 1) / columns
    items(rows) { row ->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val schmal = maxWidth < 600.dp
            val rand = if (schmal) 16.dp else 32.dp
            val abstand = if (schmal) 12.dp else 28.dp
            val breite = (maxWidth - rand * 2 - abstand * (columns - 1)) / columns
            val selected = selection.index.coerceIn(0, eintraege.lastIndex)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = rand, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(abstand),
            ) {
                val start = row * columns
                for (i in start until minOf(start + columns, eintraege.size)) {
                    TitelEintrag(m, eintraege[i], selection, i, selected, breite, columns, null)
                }
            }
        }
    }
}
