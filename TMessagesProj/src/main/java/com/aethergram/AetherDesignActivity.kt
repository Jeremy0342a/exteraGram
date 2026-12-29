// AetherGram. GPL v3 or later.
package com.aethergram

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.Toast
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ThemePreviewActivity
import java.io.File
import java.io.InputStream

class AetherDesignActivity : BasePreferencesActivity() {

    private var pattern = AetherAuto.pattern()
    private var black = AetherAuto.black()
    private var busy = false

    override fun getTitle(): String = "Дизайн из картинки"

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(uCheck(AUTO, "Менять цвета вслед за аватаркой", AetherAuto.isEnabled(), searchable = false))
        items.add(UItem.asShadow("Тема и иконка обновятся после смены аватарки. Узор и фон берутся из настроек ниже. Ярлык на рабочем столе может переместиться."))
        items.add(UItem.asHeader("Узор"))
        items.add(uCheck(LILIES, "Лилии по углам", pattern == AetherThemeGenerator.PATTERN_LILIES, searchable = false))
        items.add(uCheck(PETALS, "Летящие лепестки", pattern == AetherThemeGenerator.PATTERN_PETALS, searchable = false))
        items.add(uCheck(BLACK, "Чёрный фон", black, searchable = false))
        items.add(UItem.asShadow())
        items.add(uButton(FROM_AVATAR, "Создать из моей аватарки", searchable = false))
        items.add(uButton(FROM_GALLERY, "Выбрать другую картинку", searchable = false))
        items.add(UItem.asShadow("Откроется предпросмотр. Тема сохранится, только если её применить."))
        items.add(uButton(REPORT, "Скопировать отчёт о вылете", searchable = false))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            AUTO -> {
                AetherAuto.setEnabled(!AetherAuto.isEnabled(), pattern, black)
                listView.adapter.update(true)
            }
            LILIES -> togglePattern(AetherThemeGenerator.PATTERN_LILIES)
            PETALS -> togglePattern(AetherThemeGenerator.PATTERN_PETALS)
            BLACK -> {
                black = !black
                AetherAuto.saveStyle(pattern, black)
                listView.adapter.update(true)
            }
            REPORT -> {
                AndroidUtilities.addToClipboard(AetherCrash.report())
                toast("Отчёт скопирован, вставьте его в чат")
            }
            FROM_AVATAR -> fromAvatar()
            FROM_GALLERY -> {
                val intent = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                startActivityForResult(intent, REQUEST_IMAGE)
            }
        }
    }

    private fun togglePattern(value: Int) {
        pattern = if (pattern == value) AetherThemeGenerator.PATTERN_NONE else value
        AetherAuto.saveStyle(pattern, black)
        listView.adapter.update(true)
    }

    private fun fromAvatar() {
        val photo = userConfig.currentUser?.photo
        val file = listOfNotNull(photo?.photo_big, photo?.photo_small)
            .flatMap {
                listOf(
                    FileLoader.getInstance(currentAccount).getPathToAttach(it, true),
                    FileLoader.getInstance(currentAccount).getPathToAttach(it, false),
                )
            }
            .firstOrNull { it.exists() }
        if (file == null) {
            toast("Аватарка ещё не загружена. Откройте свой профиль или выберите картинку.")
            return
        }
        generate { file.inputStream() }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_IMAGE || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        generate { ApplicationLoader.applicationContext.contentResolver.openInputStream(uri)!! }
    }

    private fun decode(open: () -> InputStream): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, options) }
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > 1024) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return open().use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun generate(open: () -> InputStream) {
        if (busy) return
        busy = true
        val selectedPattern = pattern
        val selectedBlack = black
        Utilities.globalQueue.postRunnable {
            var result: File? = null
            try {
                val bitmap = decode(open)
                if (bitmap != null) {
                    val context = ApplicationLoader.applicationContext
                    val file = File(context.cacheDir, "aether_generated.attheme")
                    AetherThemeGenerator.generate(context, bitmap, selectedPattern, selectedBlack, file)
                    bitmap.recycle()
                    result = file
                }
            } catch (e: Exception) {
                FileLog.e(e)
            }
            AndroidUtilities.runOnUIThread {
                busy = false
                preview(result)
            }
        }
    }

    private fun preview(file: File?) {
        if (parentActivity == null) return
        val name = "AetherGram ${System.currentTimeMillis() / 1000}"
        val info = file?.let { Theme.applyThemeFile(it, name, null, true) }
        if (info == null) {
            toast("Не получилось создать тему из этой картинки")
            return
        }
        presentFragment(ThemePreviewActivity(info))
    }

    private fun toast(text: String) {
        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val LILIES = 1
        const val PETALS = 2
        const val BLACK = 3
        const val FROM_AVATAR = 4
        const val FROM_GALLERY = 5
        const val REQUEST_IMAGE = 7301
        const val AUTO = 6
        const val REPORT = 7
    }
}
