package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertIsDisplayed
import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
import io.github.auborddulit.tasknorris.domain.aisle.Aisle
import io.github.auborddulit.tasknorris.fakes.FakeAppSettings
import io.github.auborddulit.tasknorris.fakes.FakeBuiltInLists
import io.github.auborddulit.tasknorris.fakes.FakeSuggestionHistory
import io.github.auborddulit.tasknorris.ui.main.MainScreen
import io.github.auborddulit.tasknorris.ui.main.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Une liste rangée par rayon, réellement affichée (en français) et glissée au doigt. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w411dp-h891dp")
class AisleScreenTest {

    // L'activité vide qui porte les écrans n'est pas dans le manifeste de l'appli : on la déclare pour le test.
    @get:Rule(order = 0)
    val hostActivity = object : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val builtIn = FakeBuiltInLists()
    private val settings = FakeAppSettings()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val groceries = TaskList(7, "Courses", 0xFFC62828.toInt(), visible = true, accountName = "nc")

    private fun task(id: Long, title: String, done: Boolean = false) =
        Task(id, 7, title, done, sorting = id, parentId = null, isRecurring = false)

    @After
    fun tearDown() = appScope.cancel()

    private fun show() {
        builtIn.repository.lists.value = listOf(groceries)
        builtIn.repository.tasks.value = listOf(
            task(1, "3 gousses d'ail"), task(2, "1,2 kg de pommes de terre"), task(3, "3 citrons"),
            task(4, "6 bananes", done = true), task(5, "230 g de beurre"), task(6, "1 l de lait entier"),
            task(7, "375 g de farine"), task(8, "Levure chimique : 1 sachet + 10 g"), task(9, "Ficelle de cuisine"),
        )
        builtIn.status.value = BuiltInStatus(hasAccounts = true)
        settings.aisles.value = settings.aisles.value.copy(sortedLists = setOf(7L))
        val viewModel = MainViewModel(builtIn, settings, FakeSuggestionHistory(), appScope)
        compose.setContent { KitTheme { MainScreen(viewModel) } }
        compose.waitForIdle()
    }

    private fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun assertOrder(vararg texts: String) {
        val tops = texts.map(::top)
        assertEquals(texts.joinToString(), tops.sorted(), tops)
    }

    @Test
    fun cardsFollowTheAislesAndItemsTheAlphabet() {
        show()

        assertOrder(
            "Fruits et légumes", "3 gousses d'ail", "3 citrons", "1,2 kg de pommes de terre", "6 bananes",
            "Crèmerie et œufs", "230 g de beurre", "1 l de lait entier",
            "Épicerie sucrée", "375 g de farine", "Levure chimique : 1 sachet + 10 g",
            "Autres",
        )
        // « Autres » n'a pas de poignée.
        compose.onAllNodesWithContentDescription(app.getString(R.string.aisle_drag_handle)).assertCountEquals(3)
        compose.onAllNodesWithContentDescription(app.getString(R.string.item_drag_handle)).assertCountEquals(0)
    }

    @Test
    fun longPressOffersToChangeTheAisle() {
        show()

        compose.onNodeWithText("Ficelle de cuisine").performScrollTo()
        compose.onNodeWithText("Ficelle de cuisine").performTouchInput { longClick() }
        compose.onNodeWithText("Rayon : Autres").assertIsDisplayed()
        compose.onNodeWithText("Changer de rayon").performClick()
        compose.onNodeWithText("Entretien et maison").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("Entretien et maison", builtIn.repository.tags[9L])
        assertOrder("Entretien et maison", "Ficelle de cuisine")
    }

    @Test
    fun draggingAnAisleKeepsItsNewPlace() {
        show()
        val handles = compose.onAllNodesWithContentDescription(app.getString(R.string.aisle_drag_handle))
        val from = handles[2].fetchSemanticsNode().boundsInRoot.center.y

        // Comme un doigt : de petits mouvements, l'écran se redessinant entre chacun.
        var finger = from
        fun move(dy: Float) {
            handles[2].performTouchInput { moveBy(Offset(0f, dy)) }
            compose.waitForIdle()
            finger += dy
        }
        handles[2].performTouchInput { down(center) }
        move(-40f)
        // Les cartes sont repliées : on amène celle qu'on tient sur la deuxième.
        compose.onNodeWithText("3 citrons").assertDoesNotExist()
        val target = top("Crèmerie et œufs")
        while (finger > target) move(-20f)
        handles[2].performTouchInput { up() }
        compose.waitForIdle()

        val order = settings.aisles.value.orders.getValue(7L)
        assertEquals(
            listOf(Aisle.PRODUCE, Aisle.SWEET, Aisle.DAIRY),
            order.filter { it in setOf(Aisle.PRODUCE, Aisle.DAIRY, Aisle.SWEET) },
        )
        assertOrder("Fruits et légumes", "Épicerie sucrée", "Crèmerie et œufs", "Autres")
    }
}
