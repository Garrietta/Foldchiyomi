package eu.kanade.tachiyomi.ui.reader.viewer

import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.util.lang.invert
import tachiyomi.i18n.MR

/** Shown over the first page, once, so that a tap does what you expect. Blue is the way on, like everywhere else. */
private val BACK = Color.argb(0xCC, 0x55, 0x59, 0x61)
private val ONWARD = Color.argb(0xCC, 0x1E, 0x6F, 0xB8)

abstract class ViewerNavigation {

    sealed class NavigationRegion(val nameRes: StringResource, val color: Int) {
        data object MENU : NavigationRegion(MR.strings.action_menu, Color.argb(0xCC, 0x17, 0x18, 0x1B))
        data object PREV : NavigationRegion(MR.strings.nav_zone_prev, BACK)
        data object NEXT : NavigationRegion(MR.strings.nav_zone_next, ONWARD)
        data object LEFT : NavigationRegion(MR.strings.nav_zone_left, BACK)
        data object RIGHT : NavigationRegion(MR.strings.nav_zone_right, ONWARD)

        /** A tap does nothing here - for a layout that leaves the page to other gestures. */
        data object NONE : NavigationRegion(MR.strings.nav_zone_none, Color.argb(0x66, 0x80, 0x80, 0x80))
    }

    data class Region(
        val rectF: RectF,
        val type: NavigationRegion,
    ) {
        fun invert(invertMode: ReaderPreferences.TappingInvertMode): Region {
            if (invertMode == ReaderPreferences.TappingInvertMode.NONE) return this
            return this.copy(
                rectF = this.rectF.invert(invertMode),
            )
        }
    }

    private var constantMenuRegion: RectF = RectF(0f, 0f, 1f, 0.05f)

    var invertMode: ReaderPreferences.TappingInvertMode = ReaderPreferences.TappingInvertMode.NONE

    protected abstract var regionList: List<Region>

    /** Returns regions with applied inversion. */
    fun getRegions(): List<Region> {
        return regionList.map { it.invert(invertMode) }
    }

    fun getAction(pos: PointF): NavigationRegion {
        val x = pos.x
        val y = pos.y
        val region = getRegions().find { it.rectF.contains(x, y) }
        return when {
            region != null -> region.type
            constantMenuRegion.contains(x, y) -> NavigationRegion.MENU
            else -> NavigationRegion.MENU
        }
    }
}
