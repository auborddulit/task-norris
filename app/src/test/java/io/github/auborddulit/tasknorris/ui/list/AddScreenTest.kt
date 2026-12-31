package io.github.auborddulit.tasknorris.ui.list

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.tasknorris.domain.AddMode
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import io.github.auborddulit.tasknorris.domain.Task
import io.github.auborddulit.tasknorris.domain.TaskList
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

/** Ajouter un élément, réellement affiché (en français) : au champ du bas, ou par le bouton « Ajouter ». */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w411dp-h891dp")
class AddScreenTest {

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

    private val builtIn = FakeBuiltInLists()
    private val settings = FakeAppSettings()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val groceries = TaskList(7, "Courses", 0xFFC62828.toInt(), visible = true, accountName = "nc")

    @After
    fun tearDown() = appScope.cancel()

    private fun show(addMode: AddMode) {
        builtIn.repository.lists.value = listOf(groceries)
        builtIn.repository.tasks.value =
            listOf(Task(1, 7, "Pain", isDone = false, sorting = 1, parentId = null, isRecurring = false))
        builtIn.status.value = BuiltInStatus(hasAccounts = true)
        settings.display.value = settings.display.value.copy(addMode = addMode)
        val viewModel = MainViewModel(builtIn, settings, FakeSuggestionHistory(), appScope)
        compose.setContent { KitTheme { MainScreen(viewModel) } }
        compose.waitForIdle()
    }

    private fun addedTitles() = builtIn.repository.appended.map { it.second }

    @Test
    fun withoutAnAccountTheLoginScreenIsTheHomeAndTheSettingsStayWithinReach() {
        builtIn.status.value = BuiltInStatus(hasAccounts = false)
        val viewModel = MainViewModel(builtIn, settings, FakeSuggestionHistory(), appScope)
        compose.setContent { KitTheme { MainScreen(viewModel) } }
        compose.waitForIdle()

        compose.onNodeWithText("Se connecter").assertExists()
        compose.onNodeWithContentDescription("Réglages").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ajouter un compte").assertExists()
    }

    @Test
    fun aLongPressOffersToEditAnItem() {
        show(AddMode.Field)

        compose.onNodeWithText("Pain").performTouchInput { longClick() }
        compose.onNodeWithText("Modifier le texte").performClick()
        compose.waitForIdle()

        // Le panneau est refermé, et le texte se modifie dans la liste.
        compose.onNodeWithText("Supprimer").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Pain")).assertIsDisplayed()
    }

    @Test
    fun theFieldAddsWithItsPlusButton() {
        show(AddMode.Field)

        compose.onNodeWithText("Ajouter à Courses").performTextInput("Lait")
        compose.onNodeWithContentDescription("Ajouter").performClick()
        compose.waitForIdle()

        assertEquals(listOf("Lait"), addedTitles())
        compose.onNodeWithText("Lait").assertIsDisplayed()
    }

    @Test
    fun theAddButtonOpensTheFieldAndKeepsItOpen() {
        show(AddMode.Button)

        compose.onNodeWithText("Ajouter", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Ajouter à Courses").assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun theAddButtonLetsYouAddSeveralItemsInARow() {
        show(AddMode.Button)

        compose.onNodeWithText("Ajouter", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ajouter à Courses").performTextInput("Lait")
        compose.onNodeWithText("Lait").performImeAction()
        compose.waitForIdle()
        compose.onNodeWithText("Ajouter à Courses").performTextInput("Œufs")
        compose.onNodeWithContentDescription("Ajouter").performClick()
        compose.waitForIdle()

        assertEquals(listOf("Lait", "Œufs"), addedTitles())
        compose.onNodeWithText("Ajouter à Courses").assertIsDisplayed()
    }
}
