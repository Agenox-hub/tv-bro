package com.phlox.tvwebbrowser.player

import android.content.Context
import com.phlox.tvwebbrowser.webengine.MediaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PlaybackResumeTest {
    private val prefs = RuntimeEnvironment.getApplication()
        .getSharedPreferences("resume_test", Context.MODE_PRIVATE)
    private val positions = WatchPositions(prefs)
    private var now = 1_000_000L
    private val resume = PlaybackResume({ positions }, { now })
    private val page = "https://films.example/film"

    private fun media(position: Double, duration: Double? = 6000.0, playing: Boolean = true, live: Boolean = false,
                      drm: Boolean = false, source: String? = null) =
        MediaState(playing, position, duration, true, at = now, live = live, drm = drm, source = source)

    @Test
    fun aVideoGoesOnWhereItWasLeftOffOnce() {
        resume.open(page)
        assertNull(resume.onMedia(media(0.0, duration = null)))
        assertNull(resume.onMedia(media(0.0)))
        resume.onMedia(media(1200.0))
        resume.close()
        assertFalse(resume.isOpen)

        resume.open(page)
        assertNull(resume.onMedia(media(0.0, duration = null)))
        assertEquals(1200.0, resume.onMedia(media(0.0))!!, 1.0)
        assertNull(resume.onMedia(media(1200.0)))
        //another video (the length) starts from the beginning
        resume.open(page)
        assertNull(resume.onMedia(media(0.0, duration = 5000.0)))
    }

    @Test
    fun aVideoClosedBeforeItGotToItsPlaceKeepsIt() {
        positions.save(page, 1200.0, 6000.0)
        resume.open(page)
        assertNotNull(resume.onMedia(media(0.0)))
        resume.close()
        assertEquals(1200.0, positions.find(page, 6000.0)!!, 0.0)
        //closed before its length was known
        resume.open(page)
        resume.onMedia(media(0.0, duration = null))
        resume.close()
        assertNotNull(positions.find(page, 6000.0))
    }

    @Test
    fun aSiteThatGoesOnByItselfIsLeftAlone() {
        positions.save(page, 1200.0, 6000.0)
        resume.open(page, delay = 2500)
        assertNull(resume.onMedia(media(1.0)))
        now += 1000
        assertNull(resume.onMedia(media(900.0)))
        now += 5000
        assertNull(resume.onMedia(media(905.0)))
        //one that does not: after the delay
        resume.open(page, delay = 2500)
        assertNull(resume.onMedia(media(1.0)))
        now += 2600
        assertNotNull(resume.onMedia(media(3.5)))
    }

    @Test
    fun theFilmAfterAnAdGoesOn() {
        positions.save(page, 1200.0, 6000.0)
        resume.open(page)
        assertNull(resume.onMedia(media(0.0, duration = 20.0, source = "ad")))
        assertEquals(1200.0, resume.onMedia(media(0.0, source = "film"))!!, 0.0)
    }

    @Test
    fun liveProtectedAndPrivateVideosAreNotKept() {
        for (state in listOf(media(500.0, duration = null, live = true), media(500.0, drm = true))) {
            resume.open(page, resume = false)
            resume.onMedia(state)
            resume.close()
        }
        resume.open(null)
        resume.onMedia(media(500.0))
        resume.close()
        assertEquals(0, prefs.all.size)
    }

    @Test
    fun aPauseAndSomeSecondsKeepThePlace() {
        resume.open(page, resume = false)
        resume.onMedia(media(100.0))
        assertNull(positions.find(page, 6000.0))
        resume.onMedia(media(105.0, playing = false))
        assertEquals(105.0, positions.find(page, 6000.0)!!, 0.0)
        now += PlaybackResume.SAVE_INTERVAL_MS
        resume.onMedia(media(300.0))
        assertEquals(300.0, positions.find(page, 6000.0)!!, 0.0)
    }

    @Test
    fun theStartAndTheEndOfAVideoAreNoPlaceToGoBackTo() {
        positions.save(page, 20.0, 6000.0)
        assertNull(positions.find(page, 6000.0))
        positions.save(page, 3000.0, 6000.0)
        //another video of the page at its start keeps the place of this one
        positions.save(page, 5.0, 4000.0)
        assertNotNull(positions.find(page, 6000.0))
        positions.save(page, 5900.0, 6000.0)
        assertNull(positions.find(page, 6000.0))
        positions.save(page, 100.0, 200.0)
        assertEquals(0, prefs.all.size)
    }

    @Test
    fun thePlacesGoWithTheHistory() {
        positions.save(page, 1000.0, 6000.0, now = 10)
        positions.save("$page/2", 1000.0, 6000.0, now = 20)
        assertFalse(prefs.all.keys.any { it.contains("films") })
        positions.trim(15)
        assertNull(positions.find(page, 6000.0))
        //the fragment is no other page
        positions.remove(listOf("$page/2#player"))
        assertEquals(0, prefs.all.size)
        for (i in 0..WatchPositions.MAX_ENTRIES) positions.save("$page/$i", 1000.0, 6000.0, now = i.toLong())
        assertEquals(WatchPositions.MAX_ENTRIES, prefs.all.size)
        assertNull(positions.find("$page/0", 6000.0))
        positions.clear()
        assertEquals(0, prefs.all.size)
    }
}
