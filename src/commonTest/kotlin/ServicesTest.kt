import kotlin.test.*

class ServicesTest {
    @Test fun onlyVideoIdsBecomeLinks() {
        val body="""[{"title":"Test","videoId":"aB_12-34567"},{"title":"Channel"},{"title":"Bad","videoId":"?redirect=x"}]"""
        assertEquals(listOf(Video("aB_12-34567","Test")),parseVideos(body))
    }
}
