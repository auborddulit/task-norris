package io.github.auborddulit.tasknorris.data.sync

import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** La mise à jour depuis la version 0.4 précédente : la base gagne une colonne, sans rien perdre. */
@RunWith(AndroidJUnit4::class)
class SyncDatabaseUpgradeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** La base telle que la version 1 la créait, avec une tâche à envoyer. */
    private fun createVersion1(name: String) {
        context.deleteDatabase(name)
        val current = SyncDatabase(context, name)
        val statements = current.readableDatabase
            .rawQuery("SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'android_%' AND name NOT LIKE 'sqlite_%'", null)
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        current.close()
        context.deleteDatabase(name)

        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { db ->
            statements.forEach { db.execSQL(it.replace(Regex("""\s*aisle_tag TEXT,"""), "")) }
            db.execSQL("INSERT INTO accounts (id, name, principal_url, username, secret) VALUES (1, 'chuck', 'https://cloud/p/', 'chuck', 'x')")
            db.execSQL("INSERT INTO lists (id, account_id, url, name, color) VALUES (1000000000, 1, 'https://cloud/c/', 'Courses', 1)")
            val tagged = "BEGIN:VCALENDAR\r\nBEGIN:VTODO\r\nUID:a\r\nCATEGORIES:Courses,Boissons\r\nEND:VTODO\r\nEND:VCALENDAR\r\n"
            db.execSQL("INSERT INTO tasks (id, list_id, uid, body, title, dirty) VALUES (1, 1000000000, 'a', ?, 'Cidre', 1)", arrayOf(tagged))
            db.execSQL("INSERT INTO tasks (id, list_id, uid, title, dirty) VALUES (2, 1000000000, 'b', 'Neuve', 1)")
            db.version = 1
        }
    }

    @Test
    fun theUpgradeReadsSavedTagsAndKeepsAccountsListsAndUnsentChanges() {
        createVersion1("upgrade.db")

        val found = mutableListOf<Pair<String, Aisle>>()
        val db = SyncDatabase(context, "upgrade.db", onAisleFound = { _, title, aisle -> found += title to aisle })

        assertEquals("chuck", db.accounts().single().name)
        assertEquals("Courses", db.lists().single().name)
        assertEquals(2, db.pendingCount())
        val tags = db.readableDatabase.rawQuery("SELECT aisle_tag FROM tasks ORDER BY id", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        assertEquals("Boissons", tags[0])
        assertNull(tags[1])
        assertEquals("la mémoire apprend les étiquettes déjà là", listOf("Cidre" to Aisle.DRINKS), found)
        db.close()
    }
}
