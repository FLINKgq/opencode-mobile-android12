package ai.opencode.feature.transcript

import ai.opencode.feature.transcript.list.TranscriptItemID
import ai.opencode.feature.transcript.list.TranscriptSnapshotBuilder
import ai.opencode.server.model.OpenCodeTranscriptItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Port of iOS `NewMessagesListTests.swift`.
 *
 * Dropped (hosted `TranscriptListViewController` harness: whether arrivals fit is judged from
 * `UICollectionView` self-sized cell heights versus its 44 pt estimates, window attach/detach and
 * `scrollViewDidScroll` callbacks; Android judges it from LazyColumn layouts, which
 * need the Compose UI runtime):
 * - aTallArrivalAtAnEstimatedHeightIsntJudgedToFit
 * - rowsThatOnlyFitAtTheirEstimateKeepTheDivider (on screen and off)
 * - aShortArrivalFitsAndShowsAtTheEndWithoutTheDivider
 * - withTheExperimentOffEvenATallArrivalEndsAtTheBottom
 * - aWatchedReadSlidesToTheDividerOnlyWhenItDoesntFit (tall and short)
 * - rowsShrinkingBelowTheirEstimateDontRestartTheFollowerOnLanding
 * - rowsShrinkingBelowTheirEstimateDontRestartTheFollowerDuringASlide
 * - shrinkingRowsThatFitEndTheSlideAtTheEnd
 * - oneToolCallUnderWorkingFitsWithoutTheDivider
 * - whatLandedAwayIsDecidedOnceTheReaderIsBack
 * - whatLandedAwayAndDoesntFitShowsTheDividerOnReturn
 * - aDividerThatFitDoesntComeBackWhileStreaming
 * - reachingTheEndPastTheDividerClearsIt
 * - aLongArrivalMeasuresOnlyTheRowsThatProveItDoesntFit (short and long)
 * - withTheExperimentOffAWatchedReadSlidesToTheEnd (tall and short)
 * - dividerWithShortContentBelowClearsWhenReaderScrollsToEnd
 * - aFadedDividerClosesWithoutMovingTheRowsUnderIt
 * - aClearedDividerOnScreenClosesWithTheEndHeld
 * - leavingMidCollapseLandsTheDividerClosed
 * - leavingMidTurnBackLandsTheDividerOpen
 * - scrollingDuringTheFadeKeepsTheDivider
 * - browsingFarUpKeepsTheDividerOnAShortReplyScreensBelow
 * - browsingFromPreviousMarkReevaluatesFitWhenMarkMovesToShortReplyAtEnd
 * - initialOffscreenSnapshotBeforeFirstLayoutStillDecidesFitWhenShown
 * - replyThatFitsWithoutDividerHeightDoesNotShowDividerOrStopShortOfBottom
 *
 * Dropped with the bottom-anchored list (deliberate Android divergence, see
 * docs/parity/transcript.md):
 * - whatsNewFitsWithTheDividerGoneAndALittleOverflow: the divider isn't drawn until the list has
 *   decided, so its height and the overflow allowance never enter it; what's new fits when its
 *   first row's top is in view at the end.
 * - theDividerIsOnTheLastScreenAtTheEndBelowTheHeader: a divider on screen at the end, at rest,
 *   is read; the list measures it below the header through its content padding.
 */
class NewMessagesListTests {
    @Test
    fun rewindKeepsEarlierAnswersAndEditsTheLastPromptAtTheTail() {
        val entries = TranscriptEntry.build(
            listOf(
                OpenCodeTranscriptItem.UserText("u1", "One"),
                OpenCodeTranscriptItem.AssistantMarkdown("a1", "Part one"),
                OpenCodeTranscriptItem.AssistantMarkdown("a2", "Part two"),
                OpenCodeTranscriptItem.UserText("u2", "Two"),
                OpenCodeTranscriptItem.UserText("u3", "Three"),
                OpenCodeTranscriptItem.AssistantMarkdown("a3", "Done"),
            ),
        )
        val builder = TranscriptSnapshotBuilder()
        val configuration = TranscriptConfiguration(sessionID = "s", entries = entries, canRewindChat = true)
        fun targets(config: TranscriptConfiguration): List<ReplyRewind?> {
            val snapshot = builder.build(config, null, null)
            return snapshot.rows.mapNotNull { (id, row) ->
                id.takeIf { (row as? ai.opencode.feature.transcript.list.MessageRow.Entry)?.entry is TranscriptEntry.ReplyEnd }
            }.map { snapshot.props[it]?.rewind }
        }
        assertEquals(listOf(ReplyRewind("u2", false), ReplyRewind("u3", true)), targets(configuration))
        assertEquals(listOf(null, null), targets(configuration.copy(isRunning = true)))
        assertEquals(listOf(null, null), targets(configuration.copy(canRewindChat = false)))
        assertEquals(listOf(null, ReplyRewind("u3", true)), targets(configuration.copy(deliveryNotes = mapOf("u2" to "Sending"))))
    }

    @Test
    fun endContentIsTheFinalScrollingRowAndDisappearsWhenEmpty() {
        val builder = TranscriptSnapshotBuilder()
        val configuration = TranscriptConfiguration(isRunning = true, showsEndContent = true)

        val withContent = builder.build(configuration, null, null)
        assertEquals(listOf(TranscriptItemID.Working, TranscriptItemID.EndContent), withContent.items.takeLast(2))

        val withoutContent = builder.build(configuration.copy(showsEndContent = false), null, null)
        assertEquals(TranscriptItemID.Working, withoutContent.items.last())
        assertFalse(TranscriptItemID.EndContent in withoutContent.items)
    }

    /// The visible top is under the header: a divider still behind the header counts as read,
    /// one below it doesn't.
    @Test
    fun theDividerIsPassedOnceItsAboveTheHeadersEdge() {
        assertTrue(NewMessagesPlacement.isPassed(dividerMaxY = 130f, offsetY = 40f, topInset = 100f))
        assertFalse(NewMessagesPlacement.isPassed(dividerMaxY = 150f, offsetY = 40f, topInset = 100f))
    }
}
