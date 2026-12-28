package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.thoughtcrime.securesms.grouplair.ReportTour.Step
import java.io.File

class ReportTourTest {
    @get:Rule val dir = TemporaryFolder()
    private val file get() = File(dir.root, "accounts/seen")

    @Test fun walksThroughAllStepsOnce() {
        val tour = ReportTour(file)
        tour.startOnce()
        for (s in Step.entries) { assertEquals(s, tour.step.value); tour.done(s) }
        assertNull(tour.step.value)
        tour.startOnce()
        assertNull(tour.step.value)
        assertNull(ReportTour(file).apply { startOnce() }.step.value) // another account, or a new start of the app
    }

    @Test fun stoppedHalfwayStartsAgain() {
        ReportTour(file).apply { startOnce(); done(Step.INTRO); done(Step.AVATAR) }
        assertEquals(Step.INTRO, ReportTour(file).apply { startOnce() }.step.value)
    }

    @Test fun givesUpAfterAFewStarts() {
        repeat(ReportTour.MAX_STARTS) { assertEquals(Step.INTRO, ReportTour(file).apply { startOnce() }.step.value) }
        assertNull(ReportTour(file).apply { startOnce() }.step.value)
    }

    @Test fun noTourWhenItCannotBeRemembered() {
        dir.newFile("accounts") // a file where the folder should be
        assertNull(ReportTour(file).apply { startOnce() }.step.value)
    }

    @Test fun wrongOrDoubleTapsAreIgnored() {
        val tour = ReportTour(file).apply { done(Step.REPORT) }
        assertNull(tour.step.value)
        tour.startOnce(); tour.done(Step.REPORT)
        assertEquals(Step.INTRO, tour.step.value)
        tour.done(Step.INTRO); tour.done(Step.INTRO)
        assertEquals(Step.AVATAR, tour.step.value)
        tour.done(Step.AVATAR); tour.done(Step.REPORT)
        assertEquals("seen", file.readText())
    }
}
