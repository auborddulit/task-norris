package io.github.auborddulit.tasknorris.ui.list

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Les noms affichés sont ceux écrits dans Nextcloud et reconnus à la lecture. */
@RunWith(AndroidJUnit4::class)
class AisleStringsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    @Config(qualifiers = "fr")
    fun frenchNames() = assertEquals(Aisle.entries.map { it.french }, Aisle.entries.map { context.getString(it.label()) })

    @Test
    @Config(qualifiers = "en")
    fun englishNames() = assertEquals(Aisle.entries.map { it.english }, Aisle.entries.map { context.getString(it.label()) })
}
