package io.github.auborddulit.tasknorris.data.sync

import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.tasknorris.domain.AppendPlan
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.sync.SyncRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Les tâches gardées sur le téléphone : ce que l'appli y lit et y écrit, sans réseau. */
@RunWith(AndroidJUnit4::class)
class LocalTasksRepositoryTest {

    private val db = SyncDatabase(ApplicationProvider.getApplicationContext(), name = null)
    private var uid = 0
    private var changes = 0
    private val repository = LocalTasksRepository(db, newUid = { "uid-neuf-${++uid}" }, onLocalChange = { changes++ })

    private var accountId = 0L
    private var courses = 0L
    private var maison = 0L
    private var partagee = 0L

    @Before
    fun setUp() {
        accountId = db.insertAccount(
            AccountRecord(name = "chuck@cloud", principalUrl = "https://cloud/p/", username = "chuck", secret = "x"),
        )
        courses = db.insertList(ListRecord(accountId = accountId, url = "https://cloud/c/courses/", name = "Courses", color = 1))
        maison = db.insertList(ListRecord(accountId = accountId, url = "https://cloud/c/maison/", name = "Maison", color = 2))
        partagee = db.insertList(
            ListRecord(accountId = accountId, url = "https://cloud/c/partagee/", name = "Partagée", color = 3, readOnly = true),
        )
    }

    @After fun tearDown() = db.close()

    /** Une tâche déjà synchronisée : elle a une adresse sur le serveur et rien à envoyer. */
    private fun synced(
        uid: String,
        listId: Long = courses,
        parentUid: String? = null,
        done: Boolean = false,
        recurring: Boolean = false,
        sorting: Long? = null,
    ): Long = db.transaction {
        insertOrThrow(
            "tasks", null,
            rowValues(
                SyncRow(
                    listId = listId, uid = uid, href = "https://cloud/c/$listId/$uid.ics", eTag = "\"1\"",
                    body = "BEGIN:VCALENDAR\nEND:VCALENDAR", title = uid, isDone = done, parentUid = parentUid,
                    isRecurring = recurring, sorting = sorting,
                ),
            ),
        )
    }

    private fun tasks(vararg listIds: Long = longArrayOf(courses, maison, partagee)): List<Task> =
        repository.queryTasks(listIds.toSet())

    private fun plan(sorting: Long = 1000, fixes: Map<Long, Long> = emptyMap()) = AppendPlan(sorting, fixes)

    // --- Rayon ---

    @Test
    fun aCorrectedAisleIsKeptAndSent() = runBlocking {
        val id = synced("lait")

        repository.setAisle(id, "Boissons")

        assertEquals(Aisle.DRINKS, tasks().single().aisle)
        assertEquals(1, db.pendingCount())
        assertEquals(1, changes)

        // Le même rayon dans l'autre langue : rien à envoyer.
        repository.setAisle(id, "Drinks")
        assertEquals(1, changes)
    }

    @Test
    fun theAisleCannotChangeInAReadOnlyList() {
        val id = synced("lait", listId = partagee)

        assertThrows(UnsupportedOperationException::class.java) { runBlocking { repository.setAisle(id, "Boissons") } }
    }

    // --- Lecture ---

    @Test
    fun listsCarryTheirAccountAndReadOnlyState() = runBlocking {
        val lists = repository.observeLists().first()

        assertEquals(listOf("Courses", "Maison", "Partagée"), lists.map(TaskList::name))
        assertEquals(listOf(false, false, true), lists.map(TaskList::readOnly))
        assertTrue(lists.all { it.accountName == "chuck@cloud" && it.visible })
        assertEquals(SyncDatabase.FIRST_LIST_ID, lists.minOf(TaskList::id))
    }

    @Test
    fun subtasksPointToTheirParentInTheSameList() {
        val parent = synced("mere")
        val child = synced("fille", parentUid = "mere")
        synced("orpheline", parentUid = "inconnue")
        synced("ailleurs", listId = maison, parentUid = "mere")

        val byTitle = tasks().associateBy(Task::title)
        assertEquals(parent, byTitle.getValue("fille").parentId)
        assertNull(byTitle.getValue("mere").parentId)
        assertNull("mère introuvable : tâche de premier niveau", byTitle.getValue("orpheline").parentId)
        assertNull("une mère d'une autre liste ne compte pas", byTitle.getValue("ailleurs").parentId)
        assertEquals(child, byTitle.getValue("fille").id)
    }

    @Test
    fun onlyTheAskedListsAreRead() = runBlocking {
        synced("a")
        synced("b", listId = maison)
        assertEquals(listOf("b"), repository.observeTasks(setOf(maison)).first().map(Task::title))
        assertTrue(repository.observeTasks(emptySet()).first().isEmpty())
    }

    // --- Écriture ---

    @Test
    fun aNewTaskWaitsToBeSent() = runBlocking {
        val existing = synced("a", sorting = 5)

        repository.appendTask(courses, "Lait", plan(sorting = 2000, fixes = mapOf(existing to 1000L)))

        val created = db.rows(courses).single { it.title == "Lait" }
        assertEquals("uid-neuf-1", created.uid)
        assertNull("pas encore sur le serveur", created.href)
        assertTrue(created.isDirty)
        assertEquals(2000L, created.sorting)
        assertEquals(1000L, db.row(existing)!!.sorting)
        assertFalse("renuméroter l'ordre n'envoie rien", db.row(existing)!!.isDirty)
        assertEquals(1, changes)
    }

    @Test
    fun checkingMarksTheTaskToBeSent() = runBlocking {
        val id = synced("a")

        repository.setDone(id, true)

        val row = db.row(id)!!
        assertTrue(row.isDone && row.isDirty)
        assertEquals(1L, row.revision)
        assertEquals(1, db.pendingCount())
        assertEquals(1, changes)
    }

    @Test
    fun writingTheSameValueSendsNothing() = runBlocking {
        val id = synced("a", done = true)

        repository.setDone(id, true)
        repository.rename(id, "a")

        assertFalse(db.row(id)!!.isDirty)
        assertEquals(0, changes)
    }

    @Test
    fun reorderingStaysOnThePhone() = runBlocking {
        val a = synced("a", sorting = 1000)
        val b = synced("b", sorting = 2000)

        repository.reorder(mapOf(a to 2000L, b to 1000L))

        assertEquals(listOf("b", "a"), tasks(courses).sortedBy { it.sorting }.map(Task::title))
        assertEquals(0, db.pendingCount())
        assertEquals("aucune synchro demandée", 0, changes)
    }

    @Test
    fun deletingASyncedTaskKeepsATraceUntilTheServerKnows() = runBlocking {
        val id = synced("a")

        repository.delete(setOf(id))

        assertTrue(tasks().isEmpty())
        val row = db.row(id)!!
        assertTrue(row.isDeleted && row.isDirty)
        assertEquals(setOf(courses), db.listsWithTombstones())
    }

    @Test
    fun deletingATaskNeverSentLeavesNothingBehind() = runBlocking {
        repository.appendTask(courses, "Lait", plan())
        val id = tasks().single().id

        repository.delete(setOf(id))

        assertTrue(db.rows(courses).isEmpty())
        assertEquals(0, db.pendingCount())
    }

    @Test
    fun deletingATaskDeletesItsSubtasks() = runBlocking {
        val parent = synced("mere")
        synced("fille", parentUid = "mere")
        synced("petite-fille", parentUid = "fille")
        synced("voisine")

        repository.delete(setOf(parent))

        assertEquals(listOf("voisine"), tasks().map(Task::title))
        assertEquals(3, db.pendingCount())
    }

    @Test
    fun movingATaskTakesItsSubtasksAlong() = runBlocking {
        val parent = synced("mere", sorting = 10)
        synced("fille", parentUid = "mere", sorting = 20)

        repository.move(parent, maison, plan(sorting = 3000), detachFromParent = false)

        assertTrue(tasks(courses).isEmpty())
        val moved = tasks(maison).associateBy(Task::title)
        assertEquals(3000L, moved.getValue("mere").sorting)
        assertEquals(20L, moved.getValue("fille").sorting)
        assertEquals(moved.getValue("mere").id, moved.getValue("fille").parentId)
        assertEquals("les identifiants ne changent pas", parent, moved.getValue("mere").id)
        // Sur le serveur : deux suppressions dans l'ancienne liste, deux créations dans la nouvelle.
        assertEquals(4, db.pendingCount())
        assertTrue(db.rows(maison).all { it.href == null && it.isDirty })
        assertTrue(db.rows(courses).all { it.isDeleted })
    }

    @Test
    fun movingASubtaskAloneDetachesIt() = runBlocking {
        synced("mere")
        val child = synced("fille", parentUid = "mere")

        repository.move(child, maison, plan(), detachFromParent = true)

        assertNull(db.row(child)!!.parentUid)
        assertEquals(listOf("mere"), tasks(courses).map(Task::title))
    }

    @Test
    fun movingToTheSameListDoesNothing() = runBlocking {
        val id = synced("a")
        repository.move(id, courses, plan(), detachFromParent = false)
        assertEquals(0, db.pendingCount())
        assertEquals(0, changes)
    }

    // --- Refus ---

    @Test
    fun aReadOnlyListRefusesEveryChange() {
        val id = synced("x", listId = partagee)
        val other = synced("a")

        listOf<suspend () -> Unit>(
            { repository.setDone(id, true) },
            { repository.rename(id, "y") },
            { repository.delete(setOf(id)) },
            { repository.appendTask(partagee, "z", plan()) },
            { repository.move(id, courses, plan(), detachFromParent = false) },
            { repository.move(other, partagee, plan(), detachFromParent = false) },
        ).forEach { write ->
            assertThrows(UnsupportedOperationException::class.java) { runBlocking { write() } }
        }
        assertEquals(0, db.pendingCount())
        assertEquals(0, changes)
        assertEquals(listOf("a"), tasks(courses).map(Task::title))
    }

    @Test
    fun aRecurringTaskIsNotEditedHere() {
        val id = synced("r", recurring = true)

        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.setDone(id, true) } }

        assertTrue(tasks().single().isRecurring)
        assertFalse(db.row(id)!!.isDirty)
    }

    @Test
    fun aTaskThatNoLongerExistsIsIgnored() = runBlocking {
        repository.setDone(4242, true)
        repository.rename(4242, "fantôme")
        repository.delete(setOf(4242))
        assertEquals(0, changes)
    }

    @Test
    fun anUnknownListIsRefusedWithoutACrashOfTheStore() {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.appendTask(77, "Lait", plan()) } }
        assertTrue(db.rows(77).isEmpty())
    }
}
