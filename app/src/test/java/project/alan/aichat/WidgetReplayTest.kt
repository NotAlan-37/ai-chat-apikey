package project.alan.aichat

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val intro = "Kontrol\n"
private const val widget = "```widget title=\"Panel\"\n" +
    "{@body const [volume, setVolume] = DIL.useState(50)}\n" +
    "<box><text>Volume</text><slider min={0} max={100} value={volume} onChange={setVolume} /></box>\n```"

class StreamPiecesTest {
    @Test fun splitHeadersAndClosersNeverFlashCode() {
        val input = intro + widget + "\nLanjutan\n" + widget
        val first = (intro + widget).length
        for (n in 1..input.length) {
            val pieces = displayPieces(input.take(n), true)
            check(pieces.none { it.kind == PieceKind.CODE }) { "Code card at $n" }
            val cards = pieces.filter { it.kind == PieceKind.WIDGET }
            check(cards.count { it.closed } == listOf(first, input.length).count { it <= n })
            check(cards.filterNot { it.closed }.all { it.body.isEmpty() })
        }
        check(displayPieces(input, false) == splitPieces(input))
        check(displayPieces("```kt\nval a = 2\n```", true).single().kind == PieceKind.CODE)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h720dp")
class WidgetReplayTest {
    @get:Rule val ui = createComposeRule()

    @Test fun liveChatRetainsOneWidgetAndItsPosition() {
        val state = ChatState(Store(RuntimeEnvironment.getApplication()))
        state.dismissSetupPrompt(false)
        repeat(12) { state.messages.add(Msg(role = "user", content = "Pesan $it")) }
        val answer = Msg(role = "assistant", content = intro)
        state.messages.add(answer)
        val streaming = ChatState::class.java.getDeclaredMethod("setStreaming", Boolean::class.javaPrimitiveType)
        streaming.isAccessible = true
        streaming.invoke(state, true)
        ui.setContent { AiTheme { ChatScreen(state) } }
        fun emit(text: String) {
            ui.runOnIdle { state.messages[state.messages.lastIndex] = answer.copy(content = intro + text) }
            ui.waitForIdle()
        }
        var pendingY: Float? = null
        for (n in listOf(12, 30, 64, widget.length - 2, widget.length - 1)) {
            emit(widget.take(n))
            ui.onAllNodesWithText("Volume", useUnmergedTree = true).assertCountEquals(0)
            val y = ui.onNodeWithText("Menyusun widget…", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            check(pendingY == null || pendingY == y)
            pendingY = y
        }
        var anchor: Pair<Int, Float>? = null
        for (suffix in listOf("\nT", "\nTek", "\nTeks", "\nTeks lanjutan")) {
            emit(widget + suffix)
            ui.onAllNodesWithText("Menyusun widget…", useUnmergedTree = true).assertCountEquals(0)
            val label = ui.onNodeWithText("Volume", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
            val next = label.id to label.boundsInRoot.top
            check(anchor == null || anchor == next) { "Widget moved or remounted: $anchor -> $next" }
            anchor = next
        }
        ui.runOnIdle { streaming.invoke(state, false) }
        check(ui.onNodeWithText("Volume", useUnmergedTree = true).fetchSemanticsNode().id == anchor?.first)
    }
}