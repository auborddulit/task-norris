package io.github.auborddulit.tasknorris.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.fakes.FakeAgendulaProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Test d'intégration du dépôt contre un faux fournisseur qui suit le contrat d'Agendula. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ContentProviderTasksRepositoryTest {

    private val build = AgendulaBuild.RELEASE
    private lateinit var provider: FakeAgendulaProvider

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(FakeAgendulaProvider::class.java)
            .create(build.authority)
            .get()
        provider.authority = build.authority
    }

    private fun repository(dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        ContentProviderTasksRepository(
            ApplicationProvider.getApplicationContext<Context>().contentResolver,
            build,
            dispatcher,
        )

    private fun taskRow(
        id: Long,
        listId: Long = 1,
        title: String = "t$id",
        status: Int = 0,
        isClosed: Int? = if (status >= 2) 1 else 0,
        sorting: Long? = null,
        parentId: Long? = null,
        rrule: String? = null,
        originalInstanceId: Long? = null,
        deleted: Int = 0,
    ) = mutableMapOf<String, Any?>(
        "_id" to id, "list_id" to listId, "title" to title, "description" to "ignorée",
        "status" to status, "is_closed" to isClosed, "sorting" to sorting, "parent_id" to parentId,
        "rrule" to rrule, "original_instance_id" to originalInstanceId, "_deleted" to deleted,
    )

    @Test
    fun readsListsWithTheirColorAndVisibility() = runTest {
        provider.lists += mapOf(
            "_id" to 1L, "list_name" to "Courses perso", "list_color" to 0xFFC62828.toInt(),
            "visible" to 1, "account_name" to "moi@nextcloud",
        )
        provider.lists += mapOf("_id" to 2L, "list_name" to "Archives", "list_color" to null, "visible" to 0)

        val lists = repository(UnconfinedTestDispatcher(testScheduler)).observeLists().first()

        assertEquals(
            listOf(
                TaskList(1, "Courses perso", 0xFFC62828.toInt(), visible = true, accountName = "moi@nextcloud"),
                TaskList(2, "Archives", 0xFF9E9E9E.toInt(), visible = false, accountName = ""),
            ),
            lists,
        )
    }

    @Test
    fun readsTasksOfOneListAndSkipsTombstones() = runTest {
        provider.tasks += taskRow(1, title = "Lait", sorting = 10)
        provider.tasks += taskRow(2, title = "Beurre", status = 2, sorting = 20)
        provider.tasks += taskRow(3, title = "Annulée", status = 3)
        provider.tasks += taskRow(4, title = "Supprimée", deleted = 1)
        provider.tasks += taskRow(5, title = "Autre liste", listId = 2)
        provider.tasks += taskRow(6, title = "Chaque lundi", rrule = "FREQ=WEEKLY;BYDAY=MO")
        provider.tasks += taskRow(7, title = "Occurrence modifiée", originalInstanceId = 6)
        provider.tasks += taskRow(8, title = "Sous-tâche", parentId = 1, status = 1)

        val tasks = repository(UnconfinedTestDispatcher(testScheduler)).observeTasks(setOf(1)).first()

        assertEquals(
            listOf(
                Task(1, 1, "Lait", isDone = false, sorting = 10, parentId = null, isRecurring = false),
                Task(2, 1, "Beurre", isDone = true, sorting = 20, parentId = null, isRecurring = false),
                Task(3, 1, "Annulée", isDone = true, sorting = null, parentId = null, isRecurring = false),
                Task(6, 1, "Chaque lundi", isDone = false, sorting = null, parentId = null, isRecurring = true),
                Task(7, 1, "Occurrence modifiée", isDone = false, sorting = null, parentId = null, isRecurring = true),
                Task(8, 1, "Sous-tâche", isDone = false, sorting = null, parentId = 1, isRecurring = false),
            ),
            tasks,
        )
    }

    @Test
    fun readsSeveralListsAtOnce() = runTest {
        provider.tasks += taskRow(1, listId = 1)
        provider.tasks += taskRow(2, listId = 2)
        provider.tasks += taskRow(3, listId = 3)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        assertEquals(listOf(1L, 3L), repository.observeTasks(setOf(1, 3)).first().map { it.id })
        assertEquals(emptyList<Task>(), repository.observeTasks(emptySet()).first())
    }

    @Test
    fun checkingWritesStatus2AndUncheckingStatus0() = runTest {
        provider.tasks += taskRow(1, sorting = 1000)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.setDone(1, done = true)
        assertEquals(2, provider.tasks.single()["status"])
        assertEquals(true, repository.observeTasks(setOf(1)).first().single().isDone)

        repository.setDone(1, done = false)
        assertEquals(0, provider.tasks.single()["status"])
        // L'élément garde son sorting : il revient à sa place.
        assertEquals(1000L, provider.tasks.single()["sorting"])
    }

    @Test
    fun appendInsertsAndFixesSortingInOneBatch() = runTest {
        provider.tasks += taskRow(1, sorting = 1000)
        provider.tasks += taskRow(2, sorting = null)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.appendTask(1, "Café", AppendPlan(newSorting = 3000, sortingFixes = mapOf(2L to 2000L)))

        assertEquals(2000L, provider.tasks.first { it["_id"] == 2L }["sorting"])
        val added = provider.tasks.single { it["title"] == "Café" }
        assertEquals(1L, added["list_id"])
        assertEquals(3000L, added["sorting"])
        assertEquals(0, added["status"])
    }

    @Test
    fun readOnlyListRefusesWritesAndChangesNothing() = runTest {
        provider.tasks += taskRow(1, sorting = null)
        provider.writeFailure = UnsupportedOperationException("liste en lecture seule")
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        assertThrows(UnsupportedOperationException::class.java) {
            kotlinx.coroutines.runBlocking {
                repository.appendTask(1, "Café", AppendPlan(2000, mapOf(1L to 1000L)))
            }
        }
        assertThrows(UnsupportedOperationException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setDone(1, done = true) }
        }
        assertEquals(1, provider.tasks.size)
        assertEquals(null, provider.tasks.single()["sorting"])
    }

    @Test
    fun externalStorageModeRefusesWrites() = runTest {
        provider.writeFailure = IllegalStateException("Agendula fonctionne par-dessus OpenTasks")
        val repository = repository(UnconfinedTestDispatcher(testScheduler))
        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { repository.appendTask(1, "Café", AppendPlan(1000, emptyMap())) }
        }
    }

    @Test
    fun writesAreSeenByObservers() = runTest {
        val repository = repository(UnconfinedTestDispatcher(testScheduler))
        val emissions = mutableListOf<List<Task>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeTasks(setOf(1)).toList(emissions)
        }

        repository.appendTask(1, "Lait", AppendPlan(1000, emptyMap()))

        assertEquals(listOf("Lait"), emissions.last().map { it.title })
    }

    @Test
    fun toleratesMissingOptionalColumns() = runTest {
        provider.listColumns = arrayOf("_id", "list_name")
        provider.taskColumns = arrayOf("_id", "list_id", "title", "status")
        provider.lists += mapOf("_id" to 1L, "list_name" to "Mémo")
        provider.tasks += mutableMapOf<String, Any?>("_id" to 1L, "list_id" to 1L, "title" to "Fait", "status" to 2)
        provider.tasks += mutableMapOf<String, Any?>("_id" to 2L, "list_id" to 1L, "title" to "À faire", "status" to 0)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        val list = repository.observeLists().first().single()
        val tasks = repository.observeTasks(setOf(1)).first()

        assertEquals(true, list.visible)
        assertEquals(listOf(true, false), tasks.map { it.isDone })
        assertEquals(listOf(null, null), tasks.map { it.sorting })
    }

    @Test
    fun emitsAgainWhenAgendulaNotifiesAChange() = runTest {
        provider.tasks += taskRow(1)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))
        val emissions = mutableListOf<List<Task>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeTasks(setOf(1)).toList(emissions)
        }
        assertEquals(1, emissions.size)

        provider.tasks += taskRow(2)
        provider.notifyTaskChanged(2)

        assertEquals(2, emissions.size)
        assertEquals(listOf(1L, 2L), emissions.last().map { it.id })
    }

    @Test
    fun permissionErrorReachesTheCaller() = runTest {
        provider.failure = SecurityException("permission refusée")
        val repository = repository(UnconfinedTestDispatcher(testScheduler))
        assertThrows(SecurityException::class.java) {
            kotlinx.coroutines.runBlocking { repository.observeLists().first() }
        }
    }

    @Test
    fun nullCursorIsAnError() = runTest {
        provider.returnNullCursor = true
        val repository = repository(UnconfinedTestDispatcher(testScheduler))
        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { repository.observeTasks(setOf(1)).first() }
        }
    }

    @Test
    fun renameWritesTheTitle() = runTest {
        provider.tasks += taskRow(1, title = "Lait")
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.rename(1, "Lait d'avoine")

        assertEquals("Lait d'avoine", provider.tasks.single()["title"])
    }

    @Test
    fun moveChangesListAndSortingAndFixesTheTargetInOneBatch() = runTest {
        provider.tasks += taskRow(1, listId = 1, sorting = 1000)
        provider.tasks += taskRow(2, listId = 2, sorting = null)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.move(1, 2, AppendPlan(newSorting = 2000, sortingFixes = mapOf(2L to 1000L)), detachFromParent = false)

        val moved = provider.tasks.first { it["_id"] == 1L }
        assertEquals(2L, moved["list_id"])
        assertEquals(2000L, moved["sorting"])
        assertEquals(1000L, provider.tasks.first { it["_id"] == 2L }["sorting"])
    }

    @Test
    fun moveDetachesASubtaskWhenAsked() = runTest {
        provider.tasks += taskRow(1, listId = 1)
        provider.tasks += taskRow(2, listId = 1, parentId = 1)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.move(2, 3, AppendPlan(1000, emptyMap()), detachFromParent = true)

        val moved = provider.tasks.first { it["_id"] == 2L }
        assertEquals(3L, moved["list_id"])
        assertEquals(null, moved["parent_id"])
    }

    @Test
    fun deleteRemovesTasksAndTheirSubtasksFromTheList() = runTest {
        provider.tasks += taskRow(1)
        provider.tasks += taskRow(2, parentId = 1)
        provider.tasks += taskRow(3)
        provider.tasks += taskRow(4)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.delete(setOf(1, 3))

        assertEquals(listOf(4L), repository.observeTasks(setOf(1)).first().map { it.id })
    }

    @Test
    fun refusedDeleteChangesNothing() = runTest {
        provider.tasks += taskRow(1)
        provider.writeFailure = UnsupportedOperationException("liste en lecture seule")
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        assertThrows(UnsupportedOperationException::class.java) {
            kotlinx.coroutines.runBlocking { repository.delete(setOf(1)) }
        }
        assertEquals(listOf(1L), repository.observeTasks(setOf(1)).first().map { it.id })
    }

    @Test
    fun reorderWritesAllSortingsInOneBatch() = runTest {
        provider.tasks += taskRow(1, sorting = 1000)
        provider.tasks += taskRow(2, sorting = 1001)
        provider.tasks += taskRow(3, sorting = 1002)
        val repository = repository(UnconfinedTestDispatcher(testScheduler))

        repository.reorder(mapOf(3L to 2000L, 2L to 3000L))

        assertEquals(listOf(1L, 3L, 2L), repository.observeTasks(setOf(1)).first().sortedBy { it.sorting }.map { it.id })
    }
}
