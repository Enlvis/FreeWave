import kotlin.test.*
import kotlinx.coroutines.runBlocking

class ServicesTest {
    @Test fun onlyVideoIdsBecomeLinks() {
        val body="""[{"title":"Test","videoId":"aB_12-34567"},{"title":"Channel"},{"title":"Bad","videoId":"?redirect=x"}]"""
        assertEquals(listOf(Video("aB_12-34567","Test")),parseVideos(body))
    }
    @Test fun rejectsWholeCookieBeforeNetwork() = runBlocking {
        val session=SoundCloudSession()
        assertTrue(session.login("oauth_token=example; other=abc").isNotEmpty())
        assertNull(session.name)
    }
}
