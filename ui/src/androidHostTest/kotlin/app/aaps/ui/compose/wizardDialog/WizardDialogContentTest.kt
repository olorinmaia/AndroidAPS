package app.aaps.ui.compose.wizardDialog

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.aaps.core.interfaces.resources.TextRefIdRegistry
import app.aaps.core.interfaces.utils.DecimalFormatter
import app.aaps.ui.UiStringIds
import app.aaps.ui.compose.testing.textProblems
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.aaps.core.interfaces.R as InterfacesR
import app.aaps.core.ui.R as CoreUiR
import app.aaps.ui.R as UiR

/** Robolectric composable test for [WizardDialogContent]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WizardDialogContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val decimalFormatter: DecimalFormatter = mock()
    private var onLayout: (() -> Unit)? = null

    private lateinit var closeLabel: String
    private lateinit var calculationTitle: String
    private lateinit var recordOnlyBanner: SemanticsMatcher

    /** Screen reader name of the plus button of the BG input. It exists only while the BG input is open. */
    private lateinit var bgPlusButton: String
    /** Label of the open BG field. The header says "BG:", the field inside it only "BG". */
    private lateinit var bgFieldLabel: String

    /** Result extras for 71% and a +1 U correction, built from the same templates as the screen. */
    private lateinit var percentageAndCorrection: String

    /** New IOB after a result with IOB 1.0 U (stored as -1.0, as the card shows it) and a dose of 0.72 U, built from the same templates as the screen. */
    private lateinit var newIob: String

    @Before
    fun setUp() {
        // The app registers this at start. Without it every UiStrings text shows its key name.
        TextRefIdRegistry.register("ui") { name -> UiStringIds.idOf(name) }
        val ctx: Context = RuntimeEnvironment.getApplication()
        closeLabel = ctx.getString(CoreUiR.string.close)
        calculationTitle = ctx.getString(CoreUiR.string.wizard_calculation)
        // The banner is the only node with this pane title.
        recordOnlyBanner = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, ctx.getString(InterfacesR.string.bolus_recorded_only))
        bgPlusButton = ctx.getString(
            CoreUiR.string.a11y_plus_button_description,
            ctx.getString(CoreUiR.string.wizard_bg_label),
            ctx.getString(CoreUiR.string.value_with_unit, "1", UNITS)
        )
        bgFieldLabel = ctx.getString(CoreUiR.string.wizard_bg_label)
        percentageAndCorrection = ctx.getString(
            CoreUiR.string.value_in_parentheses,
            ctx.getString(
                UiR.string.wizard_percentage_and_correction,
                ctx.getString(CoreUiR.string.units_format_percent, 71),
                ctx.getString(CoreUiR.string.format_insulin_units_signed, 1.0)
            )
        )
        newIob = ctx.getString(
            CoreUiR.string.value_in_parentheses,
            ctx.getString(CoreUiR.string.wizard_new_iob, ctx.getString(InterfacesR.string.format_insulin_units, 1.72))
        )
    }

    @Test
    fun rendersAndFiresNavigateBack() {
        var back = false
        setWizard(uiState = { WizardDialogUiState() }, onNavigateBack = { back = true })
        compose.onNodeWithContentDescription(closeLabel).assertIsDisplayed()
        compose.onNodeWithContentDescription(closeLabel).performClick()
        assertThat(back).isTrue()
    }

    /** The first frames are drawn from the default state, which has no BG. That must not open the BG input. */
    @Test
    fun bgInputStaysClosedWhenTheLoadedBgIsFresh() {
        var state by mutableStateOf(WizardDialogUiState())
        setWizard(uiState = { state })
        compose.runOnIdle { state = loaded(bgAgeMinutes = 2) }
        // Closed: the field with its own label is not there. The chevron is gone for good (personal
        // build), so the field is the only sign of an open row.
        compose.onNodeWithText(bgFieldLabel).assertDoesNotExist()
    }

    @Test
    fun bgInputOpensByItselfWhenThereIsNoBg() {
        setWizard(uiState = { loaded(hasBgData = false) })
        // Open: the field is there, and the +/- belong to the field.
        compose.onNodeWithText(bgFieldLabel).assertExists()
        compose.onNodeWithContentDescription(bgPlusButton).assertExists()
    }

    /** Only a tap on "Change" may scroll to the BG input. When it opens by itself, the top of the screen stays. */
    @Test
    fun bgInputThatOpensByItselfDoesNotScroll() {
        setWizard(uiState = { loaded(hasBgData = false) })
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText(calculationTitle).assertIsDisplayed()
    }

    /** Percentage and correction are one text from the templates, not "(", values and ")" side by side. */
    @Test
    fun resultShowsPercentageAndCorrectionInOneText() {
        setWizard(uiState = { loaded().copy(hasResult = true, totalInsulin = 2.0, percentage = 71, directCorrection = 1.0) })
        compose.onNodeWithText(percentageAndCorrection).assertIsDisplayed()
    }

    /** The Correction row says what the IOB will be after the whole dose: current IOB plus the total. */
    @Test
    fun correctionRowShowsTheNewIob() {
        setWizard(uiState = { loaded().copy(hasResult = true, totalIOB = -1.0, totalInsulin = 0.72) })
        compose.onNodeWithText(newIob).performScrollTo().assertIsDisplayed()
    }

    /** Without IOB in the calculation the number would be wrong, so it is not shown. */
    @Test
    fun correctionRowHidesTheNewIobWhenIobIsNotIncluded() {
        setWizard(uiState = { loaded().copy(hasResult = true, useIOB = false, totalIOB = -1.0, totalInsulin = 0.72) })
        compose.onNodeWithText(newIob).assertDoesNotExist()
    }

    /**
     * At the width of a usual phone the plus and minus buttons stay beside the texts of the Correction row, also
     * with the New IOB line. The row puts them beside the texts only when all texts fit there on one line, and
     * the New IOB line is never on that line. With that line counted the buttons went under the texts.
     */
    @Test
    @Config(qualifiers = "w900dp-h1800dp")
    fun correctionButtonsStayBesideTheTextsWithTheNewIobLine() {
        setWizard(uiState = { loaded().copy(hasResult = true, totalIOB = -1.0, totalInsulin = 0.72) }, window = { PHONE_WIDTH to 1f })
        val ctx: Context = RuntimeEnvironment.getApplication()
        val label = compose.onNodeWithText(ctx.getString(CoreUiR.string.label_with_colon, ctx.getString(CoreUiR.string.wizard_correction)))
            .fetchSemanticsNode().boundsInRoot
        val line = compose.onNodeWithText(newIob).fetchSemanticsNode().boundsInRoot
        val plus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_correction, true, "0.10", "U"))
            .fetchSemanticsNode().boundsInRoot
        // The New IOB line is on its own line, at the start of the row.
        assertThat(line.top).isAtLeast(label.bottom)
        assertThat(line.left).isWithin(1f).of(label.left)
        // Beside the texts: the button starts above the bottom of the last text line, and right of the texts.
        assertThat(plus.top).isLessThan(line.bottom)
        assertThat(plus.left).isAtLeast(line.right)
    }

    /**
     * Carb time is one line at "Now" and with a later time. So its plus and minus buttons do not move at a tap,
     * and the next tap does not hit the alarm control. The alarm is a bell beside the value, not a switch under it.
     */
    @Test
    @Config(qualifiers = "w900dp-h1800dp")
    fun carbTimeButtonsStayInPlaceWhenTheAlarmBellShows() {
        var state by mutableStateOf(loaded().copy(alarmChecked = true))
        setWizard(uiState = { state }, onCarbTimeChange = { state = state.copy(carbTime = it.toInt()) }, window = { PHONE_WIDTH to 1f })
        val ctx: Context = RuntimeEnvironment.getApplication()
        val minutes = ctx.getString(CoreUiR.string.units_min)
        val plus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_carb_time, true, "5", minutes))
        val minus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_carb_time, false, "5", minutes))
        val bell = compose.onNodeWithContentDescription(ctx.getString(CoreUiR.string.wizard_set_alarm))
        val plusBefore = plus.fetchSemanticsNode().boundsInRoot
        val minusBefore = minus.fetchSemanticsNode().boundsInRoot
        bell.assertDoesNotExist()

        compose.onRoot().performTouchInput { click(plusBefore.center) }
        assertThat(state.carbTime).isEqualTo(5)
        val bellPlace = bell.assertIsOn().fetchSemanticsNode().boundsInRoot
        val plusAfter = plus.fetchSemanticsNode().boundsInRoot
        val minusAfter = minus.fetchSemanticsNode().boundsInRoot
        assertThat(plusAfter.top).isWithin(1f).of(plusBefore.top)
        assertThat(plusAfter.left).isWithin(1f).of(plusBefore.left)
        assertThat(minusAfter.top).isWithin(1f).of(minusBefore.top)
        // Beside the value: at the height of the buttons, and left of them.
        assertThat(bellPlace.center.y).isWithin(1f).of(minusAfter.center.y)
        assertThat(bellPlace.right).isAtMost(minusAfter.left)
    }

    /** With no chevron on the row, the bell is the only place to turn the alarm of carb time off. */
    @Test
    fun aTapOnTheCarbTimeBellTurnsTheAlarmOff() {
        var state by mutableStateOf(loaded().copy(carbTime = 5, alarmChecked = true))
        setWizard(uiState = { state }, onAlarmToggle = { state = state.copy(alarmChecked = it) })
        val ctx: Context = RuntimeEnvironment.getApplication()
        val bell = compose.onNodeWithContentDescription(ctx.getString(CoreUiR.string.wizard_set_alarm))
        bell.performScrollTo().assertIsOn().performClick()
        assertThat(state.alarmChecked).isFalse()
        bell.assertIsOff()
    }

    /** A tap on the profile row opens the list straight away, and one tap on a name picks it. Before, the list needed a tap more. */
    @Test
    fun profileRowOpensTheListAndOneTapPicksAProfile() {
        var picked = -1
        setWizard(uiState = { loaded().copy(profileNames = listOf(DAY, NIGHT)) }, onProfileSelect = { picked = it })
        // The row is one node with the current name in it. Closed, it offers to expand, which is
        // how a screen reader knows that the list is closed.
        compose.onNodeWithText(DAY)
            .performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()
        // The current profile is marked in the list, also for a screen reader.
        compose.onNode(hasText(DAY) and isSelected()).assertExists()
        compose.onNode(hasText(NIGHT) and isSelected()).assertDoesNotExist()
        compose.onNodeWithText(NIGHT).performClick()
        assertThat(picked).isEqualTo(1)
        // The pick closes the list. The row still shows Day, because this state does not change.
        compose.onNodeWithText(NIGHT).assertDoesNotExist()
    }

    @Test
    fun recordOnlyBannerStaysOnScreenWhenTheUserScrollsDown() {
        setWizard(uiState = { loaded(bgAgeMinutes = 2, forcedRecordOnly = true) })
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.onNode(recordOnlyBanner).assertIsDisplayed()
    }

    @Test
    fun correctionButtonsStayInPlaceWhenTheCalculationArrivesAfterTheInputChange() {
        checkCorrectionButtonPositions(expanded = false)
    }

    // Personal build: the release also runs this check and the percentage check with the row open.
    // Those two tests are not here. The Correction and Percentage rows have no chevron in this build,
    // so they never open. The `expanded` parameter stays, so a later merge of the release is simple.
    private fun checkCorrectionButtonPositions(expanded: Boolean) {
        var state by mutableStateOf(loaded().copy(hasResult = true, calculationExpanded = true, totalInsulin = 1.0, showNotes = true))
        setWizard(
            uiState = { state },
            onDirectCorrectionChange = { state = state.copy(directCorrection = it) }
        )
        if (expanded) {
            val ctx: Context = RuntimeEnvironment.getApplication()
            compose.onNodeWithContentDescription(
                ctx.getString(CoreUiR.string.a11y_expand_button_description, ctx.getString(CoreUiR.string.wizard_correction))
            ).performScrollTo().performClick()
        }
        val plus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_correction, true, "0.10", "U"))
        val minus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_correction, false, "0.10", "U"))
        plus.performScrollTo().assertIsDisplayed()
        val top = plus.fetchSemanticsNode().boundsInRoot.top
        val plusPosition = plus.fetchSemanticsNode().boundsInRoot.center
        val minusPosition = minus.fetchSemanticsNode().boundsInRoot.center
        val placedPositions = recordPlacedPositions(plus.fetchSemanticsNode())

        compose.onRoot().performTouchInput { click(plusPosition) }
        assertThat(state.directCorrection).isWithin(0.001).of(0.1)
        assertThat(plus.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(top)
        compose.runOnIdle { state = state.copy(insulinFromCorrection = state.directCorrection) }
        plus.assertIsDisplayed()
        assertThat(plus.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(top)

        compose.onRoot().performTouchInput { click(minusPosition) }
        compose.runOnIdle { state = state.copy(insulinFromCorrection = state.directCorrection) }
        assertThat(state.directCorrection).isEqualTo(0.0)
        plus.assertIsDisplayed()
        assertThat(plus.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(top)
        assertPlacedPositions(placedPositions, top)
    }

    @Test
    fun percentageButtonsStayInPlaceWhenSubtotalRowsAppearAndDisappear() {
        checkPercentageButtonPositions(expanded = false)
    }

    @Test
    fun percentageButtonsStayInPlaceAtTheBottomWhenTheScrollLimitShrinks() {
        checkPercentageButtonPositions(expanded = false, atBottom = true)
    }

    /**
     * No text of the calculator is broken or cut at a phone width, up to the largest font. At font 2.0
     * "Correction:" broke before its colon beside its plus and minus buttons; now the buttons go under it.
     */
    @Test
    @Config(qualifiers = "w900dp-h1800dp")
    fun nothingIsBrokenAtAnyPhoneWidthOrFont() {
        var window by mutableStateOf(320 to 1f)
        setWizard(
            uiState = { loaded().copy(hasResult = true, calculationExpanded = true, totalInsulin = 1.0, insulinFromCorrection = 0.5) },
            window = { window }
        )
        val problems = mutableListOf<String>()
        for (fontScale in listOf(1f, 1.3f, 2f)) {
            for (widthDp in 320..480 step 80) {
                window = widthDp to fontScale
                compose.waitForIdle()
                problems += compose.textProblems("$widthDp dp, font $fontScale")
            }
        }
        assertThat(problems).isEmpty()
    }

    private fun checkPercentageButtonPositions(expanded: Boolean, atBottom: Boolean = false) {
        var state by mutableStateOf(
            loaded().copy(hasResult = true, calculationExpanded = true, totalInsulin = 1.0, showNotes = !atBottom, simpleMode = atBottom)
        )
        setWizard(uiState = { state }, onPercentageChange = { state = state.copy(percentage = it.toInt()) })
        if (expanded) {
            val ctx: Context = RuntimeEnvironment.getApplication()
            compose.onNodeWithContentDescription(
                ctx.getString(CoreUiR.string.a11y_expand_button_description, ctx.getString(CoreUiR.string.wizard_use_percentage))
            ).performScrollTo().performClick()
        }
        val plus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_use_percentage, true, "5", "%"))
        val minus = compose.onNodeWithContentDescription(stepDescription(CoreUiR.string.wizard_use_percentage, false, "5", "%"))
        plus.performScrollTo().assertIsDisplayed()
        if (atBottom) {
            val scroll = compose.onNode(hasScrollAction())
            val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
            compose.runOnIdle { assertThat(range.value()).isEqualTo(range.maxValue()) }
        }
        val top = plus.fetchSemanticsNode().boundsInRoot.top
        val plusPosition = plus.fetchSemanticsNode().boundsInRoot.center
        val minusPosition = minus.fetchSemanticsNode().boundsInRoot.center
        val placedPositions = recordPlacedPositions(plus.fetchSemanticsNode())

        repeat(2) {
            compose.onRoot().performTouchInput { click(plusPosition) }
            assertThat(state.percentage).isEqualTo(105)
            plus.assertIsDisplayed()
            assertThat(plus.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(top)
            compose.onRoot().performTouchInput { click(minusPosition) }
            assertThat(state.percentage).isEqualTo(100)
            plus.assertIsDisplayed()
            assertThat(plus.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(top)
        }
        assertPlacedPositions(placedPositions, top)

        compose.onNode(hasScrollAction()).performScrollToNode(hasText(calculationTitle))
        val titleTop = compose.onNodeWithText(calculationTitle).fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { state = state.copy(percentage = 105) }
        compose.onNodeWithText(calculationTitle).assertIsDisplayed()
        assertThat(compose.onNodeWithText(calculationTitle).fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(titleTop)
    }

    private fun stepDescription(labelId: Int, increase: Boolean, step: String, unit: String): String {
        val ctx: Context = RuntimeEnvironment.getApplication()
        return ctx.getString(
            if (increase) CoreUiR.string.a11y_plus_button_description else CoreUiR.string.a11y_min_button_description,
            ctx.getString(labelId),
            ctx.getString(CoreUiR.string.value_with_unit, step, unit)
        )
    }

    /** Records the first placement of each state change, before any late scroll correction. */
    private fun recordPlacedPositions(button: SemanticsNode): MutableList<Float> {
        val positions = mutableListOf<Float>()
        onLayout = { positions.add(button.boundsInRoot.top) }
        return positions
    }

    private fun assertPlacedPositions(positions: List<Float>, expectedTop: Float) {
        assertThat(positions).isNotEmpty()
        positions.forEach { position -> assertThat(position).isWithin(1f).of(expectedTop) }
    }

    private fun loaded(hasBgData: Boolean = true, bgAgeMinutes: Int = 0, forcedRecordOnly: Boolean = false) =
        WizardDialogUiState(
            initialized = true,
            bg = if (hasBgData) 120.0 else 0.0,
            maxCarbs = 100,
            maxBolus = 10.0,
            hasBgData = hasBgData,
            bgAgeMinutes = bgAgeMinutes,
            forcedRecordOnly = forcedRecordOnly
        )

    /**
     * [uiState] is read inside the composition, so a test can change the state after the first frame.
     * [window], when given, is the width in dp and the system font scale, read the same way.
     */
    private fun setWizard(
        uiState: () -> WizardDialogUiState,
        onNavigateBack: () -> Unit = {},
        onProfileSelect: (Int) -> Unit = {},
        onPercentageChange: (Double) -> Unit = {},
        onDirectCorrectionChange: (Double) -> Unit = {},
        onCarbTimeChange: (Double) -> Unit = {},
        onAlarmToggle: (Boolean) -> Unit = {},
        window: (() -> Pair<Int, Float>)? = null
    ) {
        compose.setContent {
            val size = window?.invoke()
            if (size == null) wizard(uiState, onNavigateBack, onProfileSelect, onPercentageChange, onDirectCorrectionChange, onCarbTimeChange, onAlarmToggle)
            else CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, size.second)) {
                Box(Modifier.requiredSize(size.first.dp, WINDOW_HEIGHT)) {
                    wizard(uiState, onNavigateBack, onProfileSelect, onPercentageChange, onDirectCorrectionChange, onCarbTimeChange, onAlarmToggle)
                }
            }
        }
    }

    @Composable
    private fun wizard(
        uiState: () -> WizardDialogUiState,
        onNavigateBack: () -> Unit,
        onProfileSelect: (Int) -> Unit,
        onPercentageChange: (Double) -> Unit,
        onDirectCorrectionChange: (Double) -> Unit,
        onCarbTimeChange: (Double) -> Unit,
        onAlarmToggle: (Boolean) -> Unit
    ) {
        MaterialTheme {
            val state = uiState()
            Box(Modifier.onGloballyPositioned(remember(state) { { onLayout?.invoke() } })) {
                WizardDialogContent(
                    uiState = state,
                    decimalFormatter = decimalFormatter,
                    unitsLabel = UNITS,
                    onBgChange = {},
                    onCarbsChange = {},
                    onAddCarbs = {},
                    onCarbsTypeChange = {},
                    onPercentageChange = onPercentageChange,
                    onDirectCorrectionChange = onDirectCorrectionChange,
                    onCarbTimeChange = onCarbTimeChange,
                    onNotesChange = {},
                    onProfileSelect = onProfileSelect,
                    onBgToggle = {},
                    onTTToggle = {},
                    onTrendToggle = {},
                    onIOBToggle = {},
                    onCOBToggle = {},
                    onAlarmToggle = onAlarmToggle,
                    onCalculationExpandToggle = {},
                    onNavigateBack = onNavigateBack,
                    onConfirmClick = {},
                    onSettingsClick = {}
                )
            }
        }
    }

    private companion object {

        /** Taller than the calculator at any width and font here, so the whole of it is laid out */
        val WINDOW_HEIGHT = 1700.dp
        const val UNITS = "mg/dl"

        /** Width in dp of a usual phone, for example a Galaxy Z Flip5 */
        const val PHONE_WIDTH = 360
        const val DAY = "Day"
        const val NIGHT = "Night"
    }
}
