import kotlin.test.*

class UpdateTest {
    private fun body(build:Int,url:String="https://github.com/Enlvis/FreeWave/releases/download/v0.2-beta/a.exe")="""{"build":$build,"version":"0.2 beta","files":{"windows":{"url":"$url","sha256":"ab"}}}"""
    @Test fun findsOnlyNewer() {
        assertEquals(20,parseRelease(body(20),"windows",19)?.build)
        assertNull(parseRelease(body(19),"windows",19))
        assertNull(parseRelease(body(20),"tv",19))
    }
    @Test fun ignoresOtherSites() = assertNull(parseRelease(body(20,"https://example.com/a.exe"),"windows",1))
}
