import kotlin.test.*

class ReelTest {
    @Test fun loopsBothWays() {
        val r=Reel()
        assertEquals(listOf(0f,1f,-2f,-1f),(0..3).map { r.away(it,4) })
        r.take(); r.pull(.5f); assertEquals(-.5f,r.at); r.drop(0f)
        assertEquals(-1,r.goal); r.at=-1f; assertEquals(3,r.current(4)); assertEquals(1f,r.away(0,4))
        r.at=400f; assertEquals(0,r.current(4)); assertEquals(0,r.current(1)); assertEquals(1f,r.cover(0,1)); assertEquals(0f,kotlin.math.abs(r.away(0,1)))
    }
    @Test fun alwaysOneOpaqueBackground() {
        val r=Reel()
        for(count in 1..5) for(step in -40..40) {
            r.at=step/8f
            val seen=(0 until count).map { r.cover(it,count) }
            assertTrue(seen.any { it==1f },"$count ${r.at} $seen"); assertTrue(seen.count { it>0f }<=2,"$count ${r.at} $seen")
        }
    }
    @Test fun shortTouchStays() {
        val r=Reel()
        r.take(); r.pull(-.05f); r.drop(0f); assertEquals(0,r.goal)
        r.take(); r.pull(-.05f); r.drop(-2f); assertEquals(1,r.goal)
        r.at=1f; r.show(0,4); assertEquals(0,r.goal); r.at=0f; r.show(3,4); assertEquals(-1,r.goal)
    }
}
