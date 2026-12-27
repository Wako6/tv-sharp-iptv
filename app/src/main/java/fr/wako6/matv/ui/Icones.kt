package fr.wako6.matv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Les pictogrammes de l'application, tracés au trait sur une grille de 24 (jeu Feather, licence MIT).
 * `plein` : la forme est remplie au lieu d'être tracée.
 */
enum class Icone(val traces: List<String>, val plein: Boolean = false) {
    ACCUEIL(listOf("M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M9 22V12h6v10")),
    RECHERCHE(listOf("M3 11a8 8 0 1 0 16 0a8 8 0 1 0 -16 0", "M21 21l-4.35-4.35")),
    FILMS(
        listOf(
            "M4.18 2h15.64A2.18 2.18 0 0 1 22 4.18v15.64A2.18 2.18 0 0 1 19.82 22H4.18A2.18 2.18 0 0 1 2 19.82V4.18A2.18 2.18 0 0 1 4.18 2z",
            "M7 2v20", "M17 2v20", "M2 12h20", "M2 7h5", "M2 17h5", "M17 17h5", "M17 7h5",
        ),
    ),
    SERIES(listOf("M4 7h16a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z", "M17 2l-5 5-5-5")),
    DIRECT(
        listOf(
            "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M16.24 7.76a6 6 0 0 1 0 8.49m-8.48-.01a6 6 0 0 1 0-8.49m11.31-2.82a10 10 0 0 1 0 14.14m-14.14 0a10 10 0 0 1 0-14.14",
        ),
    ),
    GUIDE(listOf("M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M16 2v4", "M8 2v4", "M3 10h18")),
    LISTE(listOf("M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z")),
    REGLAGES(
        listOf(
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 " +
                "1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06" +
                "a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2" +
                "h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33" +
                "H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06" +
                "a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2" +
                "h-.09a1.65 1.65 0 0 0-1.51 1z",
        ),
    ),
    LECTURE(listOf("M6 3.5l13.5 8.5-13.5 8.5z"), plein = true),
    PLUS(listOf("M12 5v14", "M5 12h14")),
    INFOS(listOf("M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M12 16v-4", "M12 8h.01")),
    SUITE(listOf("M9 18l6-6-6-6")),
    PAUSE(listOf("M6 4h4v16H6z", "M14 4h4v16h-4z"), plein = true),
    SUIVANT(listOf("M5 4l10 8-10 8V4z", "M19 5v14")),
    DEBUT(listOf("M1 4v6h6", "M3.51 15a9 9 0 1 0 2.13-9.36L1 10")),
    AUDIO(listOf("M11 5L6 9H2v6h4l5 4V5z", "M19.07 4.93a10 10 0 0 1 0 14.14M15.54 8.46a5 5 0 0 1 0 7.07")),
    SOUS_TITRES(listOf("M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z")),
    EPISODES(listOf("M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01")),
    COCHE(listOf("M20 6L9 17l-5-5")),
    EXTRAIT(listOf("M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0z", "M10 8l6 4-6 4V8z")),
}

@Composable
fun Pictogramme(icone: Icone, modifier: Modifier = Modifier, taille: Dp = 22.dp, couleur: Color = Couleurs.texte) {
    val traces: List<Path> = remember(icone) { icone.traces.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(taille)) {
        val facteur = size.minDimension / 24f
        scale(facteur, facteur, pivot = Offset.Zero) {
            for (trace in traces) {
                if (icone.plein) drawPath(trace, couleur)
                else drawPath(trace, couleur, style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** L'emblème : une planète et son anneau, le nom dessous. */
@Composable
fun Logo(modifier: Modifier = Modifier, taille: Dp = 34.dp, avecNom: Boolean = true) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(taille, taille * 0.78f)) {
            val centre = Offset(size.width * 0.5f, size.height * 0.52f)
            val rayon = size.height * 0.36f
            val trait = size.height * 0.07f
            // la planète : un cercle ouvert, comme entamé par l'anneau
            drawArc(
                Couleurs.titre, startAngle = 150f, sweepAngle = 250f, useCenter = false,
                topLeft = Offset(centre.x - rayon, centre.y - rayon), size = Size(rayon * 2, rayon * 2),
                style = Stroke(trait, cap = StrokeCap.Round),
            )
            rotate(-22f, centre) {
                drawArc(
                    Couleurs.accent, startAngle = -35f, sweepAngle = 250f, useCenter = false,
                    topLeft = Offset(centre.x - rayon * 1.75f, centre.y - rayon * 0.5f), size = Size(rayon * 3.5f, rayon),
                    style = Stroke(trait * 0.8f, cap = StrokeCap.Round),
                )
            }
            drawCircle(Couleurs.accent, trait * 0.9f, Offset(centre.x + rayon * 1.55f, centre.y - rayon * 0.95f))
        }
        if (avecNom) {
            Spacer(Modifier.height(3.dp))
            Texte("ORBIT", taille = 9.sp, gras = true, couleur = Couleurs.titre, espacement = 2.6.sp)
        }
    }
}
