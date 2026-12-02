package com.romanianguy.klover.ui.profiles

import com.romanianguy.klover.data.profiles.SavedProfile
import com.romanianguy.klover.data.servers.MergeGroup

// what the picker shows for one person: a profile, or the profiles merged into one. The profile that stands for a merged
// group is the one used last, and it is the one that is signed in when the tile is chosen
internal data class PickerTile(val profile: SavedProfile, val members: List<SavedProfile>) {
    val merged: Boolean get() = members.size > 1

    fun holds(key: String?): Boolean = key != null && members.any { it.key == key }
}

internal fun pickerTiles(all: List<SavedProfile>, groups: List<MergeGroup>): List<PickerTile> {
    val seen = HashSet<String>()
    val tiles = ArrayList<PickerTile>()
    for (profile in all) {
        if (profile.key in seen) continue
        val group = groups.firstOrNull { profile.key in it.keys }
        val members = group?.keys?.mapNotNull { key -> all.firstOrNull { it.key == key } }.orEmpty().ifEmpty { listOf(profile) }
        seen += members.map { it.key }
        tiles += PickerTile(members.maxBy { it.usedAt }, members)
    }
    return tiles
}
