package io.github.auborddulit.tasknorris.data.share

import android.database.Cursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.tasknorris.data.sync.AccountRecord
import io.github.auborddulit.tasknorris.data.sync.ListRecord
import io.github.auborddulit.tasknorris.data.sync.LocalTasksRepository
import io.github.auborddulit.tasknorris.data.sync.SyncDatabase
import io.github.auborddulit.tasknorris.data.sync.rowValues
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ce que les autres applis lisent des listes de la synchro intégrée, et ce qu'elles ne peuvent pas faire. */
@RunWith(AndroidJUnit4::class)
class SharedTasksProviderTest {

    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private var builtIn = true
    private val provider = SharedTasksProvider().apply {
        source = { if (builtIn) LocalTasksRepository(db) else null }
    }

    private var courses = 0L
    private var maison = 0L

    @Before
    fun setUp() {
        val account = db.insertAccount(
            AccountRecord(name = "chuck@cloud", principalUrl = "https://cloud/p/", username = "chuck", secret = "secret"),
        )
        courses = db.insertList(ListRecord(accountId = account, url = "https://cloud/c/courses/", name = "Courses", color = 0xFFC62828.toInt()))
        maison = db.insertList(
            ListRecord(accountId = account, url = "https://cloud/c/maison/", name = "Maison", color = 2, readOnly = true),
        )
        task(courses, "pain", "Pain", sorting = 1000)
        task(courses, "lessive", "Lessive", done = true)
        task(courses, "farine", "Farine", parentUid = "pain")
        task(courses, "efface", "Effacé", deleted = true)
        task(maison, "ampoule", "Ampoule")
    }

    @After fun tearDown() = db.close()

    private fun task(
        listId: Long,
        uid: String,
        title: String,
        done: Boolean = false,
        parentUid: String? = null,
        sorting: Long? = null,
        deleted: Boolean = false,
    ) = db.transaction {
        insertOrThrow(
            "tasks", null,
            rowValues(
                SyncRow(
                    listId = listId, uid = uid, title = title, isDone = done, parentUid = parentUid,
                    sorting = sorting, isDeleted = deleted, body = "BEGIN:VCALENDAR\nEND:VCALENDAR",
                ),
            ),
        )
    }

    private fun uri(path: String) = Uri.parse("content://io.github.auborddulit.tasknorris.tasks/$path")

    private fun Cursor.rows(): List<Map<String, Any?>> = use {
        buildList {
            while (moveToNext()) {
                add(
                    columnNames.associateWith { name ->
                        val i = getColumnIndexOrThrow(name)
                        when (getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> null
                            Cursor.FIELD_TYPE_INTEGER -> getLong(i)
                            else -> getString(i)
                        }
                    },
                )
            }
        }
    }

    private fun query(path: String, projection: Array<String>? = null) =
        provider.query(uri(path), projection, null, null, null).rows()

    @Test
    fun listsShowNameColorAccountAndReadOnlyState() {
        assertEquals(
            listOf(
                mapOf("_id" to courses, "list_name" to "Courses", "list_color" to 0xFFC62828.toInt().toLong(), "account_name" to "chuck@cloud", "read_only" to 0L),
                mapOf("_id" to maison, "list_name" to "Maison", "list_color" to 2L, "account_name" to "chuck@cloud", "read_only" to 1L),
            ),
            query("tasklists"),
        )
    }

    @Test
    fun tasksCarryTheirListStateAndParentButNotDeletedOnes() {
        val rows = query("tasks").associateBy { it["title"] }
        assertEquals(setOf("Pain", "Lessive", "Farine", "Ampoule"), rows.keys)
        assertEquals(0L, rows.getValue("Pain")["is_closed"])
        assertEquals(1L, rows.getValue("Lessive")["is_closed"])
        assertEquals(1000L, rows.getValue("Pain")["sorting"])
        assertEquals(rows.getValue("Pain")["_id"], rows.getValue("Farine")["parent_id"])
        assertEquals(0xFFC62828.toInt().toLong(), rows.getValue("Pain")["list_color"])
        assertEquals(maison, rows.getValue("Ampoule")["list_id"])
    }

    @Test
    fun listIdParameterKeepsOnlyThoseLists() {
        val rows = provider.query(uri("tasks?list_id=$maison"), null, null, null, null).rows()
        assertEquals(listOf("Ampoule"), rows.map { it["title"] })
    }

    @Test
    fun projectionChoosesTheColumns() {
        assertEquals(listOf(mapOf("list_name" to "Courses"), mapOf("list_name" to "Maison")), query("tasklists", arrayOf("list_name")))
    }

    @Test
    fun nothingIsSharedInAgendulaMode() {
        builtIn = false
        assertEquals(emptyList<Map<String, Any?>>(), query("tasklists"))
        assertEquals(emptyList<Map<String, Any?>>(), query("tasks"))
    }

    @Test
    fun accountsAndPasswordsCannotBeReached() {
        assertThrows(IllegalArgumentException::class.java) { query("accounts") }
        assertThrows(IllegalArgumentException::class.java) { query("tasklists", arrayOf("secret")) }
        assertThrows(IllegalArgumentException::class.java) {
            provider.query(uri("tasks"), null, "1 = 1) UNION SELECT secret FROM accounts --", null, null)
        }
        assertThrows(IllegalArgumentException::class.java) { provider.query(uri("tasks"), null, null, null, "title") }
        assertThrows(IllegalArgumentException::class.java) { provider.query(uri("tasks?list_id=x"), null, null, null, null) }
    }

    @Test
    fun nothingCanBeWritten() {
        assertThrows(UnsupportedOperationException::class.java) { provider.insert(uri("tasks"), null) }
        assertThrows(UnsupportedOperationException::class.java) { provider.update(uri("tasks"), null, null, null) }
        assertThrows(UnsupportedOperationException::class.java) { provider.delete(uri("tasks"), null, null) }
    }

    @Test
    fun everyWriteTellsTheOtherApps() {
        var told = 0
        val watched = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null, onChanged = { told++ })
        watched.insertAccount(AccountRecord(name = "a@b", principalUrl = "https://b/", username = "a", secret = null))
        watched.close()
        assertEquals(1, told)
    }
}
