// AetherGram. GPL v3 or later.
package com.aethergram

import android.view.View
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AetherGhostActivity : BasePreferencesActivity() {

    private val options = listOf(
        AetherGhost.HIDE_READ to "Не отправлять «прочитано»",
        AetherGhost.HIDE_TYPING to "Не отправлять «печатает»",
        AetherGhost.HIDE_ONLINE to "Не показывать «в сети»",
    )

    override fun getTitle(): String = "Ghost Mode"

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        options.forEachIndexed { index, (key, title) ->
            items.add(uCheck(index + 1, title, AetherGhost.get(key), searchable = false))
        }
        items.add(
            UItem.asShadow(
                "Прочитанные чаты отмечаются только на этом телефоне и после перезапуска могут " +
                    "снова стать непрочитанными. Отправка сообщения всё равно выдаёт, что вы в сети " +
                    "и прочитали чат. Просмотры историй не скрываются."
            )
        )
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val option = options.getOrNull(item.id - 1) ?: return
        toggleBooleanSettingAndRefresh(item) { AetherGhost.set(option.first, it) }
    }
}
