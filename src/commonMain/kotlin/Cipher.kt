import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** SHA-256 z normy FIPS 180-4. */
internal fun sha256(data:ByteArray):ByteArray {
    val h=intArrayOf(0x6a09e667,-0x4498517b,0x3c6ef372,-0x5ab00ac6,0x510e527f,-0x64fa9774,0x1f83d9ab,0x5be0cd19)
    val size=(data.size+9+63)/64*64
    val text=data.copyOf(size)
    text[data.size]=0x80.toByte()
    val bits=data.size*8L
    for(i in 0..7) text[size-1-i]=(bits ushr 8*i).toByte()
    val w=IntArray(64)
    for(block in 0 until size step 64) {
        for(i in 0..15) w[i]=(text[block+4*i].toInt() and 255 shl 24) or (text[block+4*i+1].toInt() and 255 shl 16) or (text[block+4*i+2].toInt() and 255 shl 8) or (text[block+4*i+3].toInt() and 255)
        for(i in 16..63) {
            val a=w[i-15]; val b=w[i-2]
            w[i]=w[i-16]+(a.rotateRight(7) xor a.rotateRight(18) xor (a ushr 3))+w[i-7]+(b.rotateRight(17) xor b.rotateRight(19) xor (b ushr 10))
        }
        val s=h.copyOf()
        for(i in 0..63) {
            val e=s[4]; val a=s[0]
            val x=s[7]+(e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25))+((e and s[5]) xor (e.inv() and s[6]))+round[i]+w[i]
            val y=(a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22))+((a and s[1]) xor (a and s[2]) xor (s[1] and s[2]))
            for(j in 7 downTo 1) s[j]=s[j-1]
            s[4]+=x; s[0]=x+y
        }
        for(i in 0..7) h[i]+=s[i]
    }
    return ByteArray(32) { (h[it/4] ushr 24-8*(it%4)).toByte() }
}
/** Stałe SHA-256: części ułamkowe pierwiastków sześciennych z 64 pierwszych liczb pierwszych. */
private val round=("428a2f9871374491b5c0fbcfe9b5dba53956c25b59f111f1923f82a4ab1c5ed5d807aa9812835b01243185be550c7dc372be5d7480deb1fe9bdc06a7c19bf174"+
    "e49b69c1efbe47860fc19dc6240ca1cc2de92c6f4a7484aa5cb0a9dc76f988da983e5152a831c66db00327c8bf597fc7c6e00bf3d5a7914706ca635114292967"+
    "27b70a852e1b21384d2c6dfc53380d13650a7354766a0abb81c2c92e92722c85a2bfe8a1a81a664bc24b8b70c76c51a3d192e819d6990624f40e3585106aa070"+
    "19a4c1161e376c082748774c34b0bcb5391c0cb34ed8aa4a5b9cca4f682e6ff3748f82ee78a5636f84c878148cc7020890befffaa4506cebbef9a3f7c67178f2").chunked(8).map { it.toUInt(16).toInt() }.toIntArray()

internal fun hmac(key:ByteArray,data:ByteArray):ByteArray {
    val k=(if(key.size>64) sha256(key) else key).copyOf(64)
    fun pad(x:Int)=ByteArray(64) { (k[it].toInt() xor x).toByte() }
    return sha256(pad(0x5c)+sha256(pad(0x36)+data))
}

/** Szyfr strumieniowy ChaCha20 z RFC 8439. Ta sama funkcja szyfruje i odszyfrowuje. */
internal fun chacha(key:ByteArray,nonce:ByteArray,data:ByteArray,from:Int=1):ByteArray {
    fun word(b:ByteArray,i:Int)=(b[i].toInt() and 255) or (b[i+1].toInt() and 255 shl 8) or (b[i+2].toInt() and 255 shl 16) or (b[i+3].toInt() and 255 shl 24)
    val start=IntArray(16)
    intArrayOf(0x61707865,0x3320646e,0x79622d32,0x6b206574).copyInto(start)
    for(i in 0..7) start[4+i]=word(key,4*i)
    for(i in 0..2) start[13+i]=word(nonce,4*i)
    val out=data.copyOf()
    for(block in 0..(data.size-1)/64) {
        start[12]=from+block
        val s=start.copyOf()
        fun quarter(a:Int,b:Int,c:Int,d:Int) {
            s[a]+=s[b]; s[d]=(s[d] xor s[a]).rotateLeft(16)
            s[c]+=s[d]; s[b]=(s[b] xor s[c]).rotateLeft(12)
            s[a]+=s[b]; s[d]=(s[d] xor s[a]).rotateLeft(8)
            s[c]+=s[d]; s[b]=(s[b] xor s[c]).rotateLeft(7)
        }
        repeat(10) {
            for(i in 0..3) quarter(i,4+i,8+i,12+i)
            quarter(0,5,10,15); quarter(1,6,11,12); quarter(2,7,8,13); quarter(3,4,9,14)
        }
        for(i in 0..63) { val at=block*64+i; if(at<out.size) out[at]=(out[at].toInt() xor ((s[i/4]+start[i/4]) ushr 8*(i%4))).toByte() }
    }
    return out
}

/** Losowość z generatora systemu, którego używa Uuid na każdej platformie. */
@OptIn(ExperimentalUuidApi::class)
internal fun chance(size:Int=32):ByteArray {
    var out=ByteArray(0)
    while(out.size<size) out+=sha256(Uuid.random().toByteArray()+Uuid.random().toByteArray())
    return out.copyOf(size)
}
internal fun ByteArray.hex()=joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }
internal fun String.unhex()=ByteArray(length/2) { substring(2*it,2*it+2).toInt(16).toByte() }

/**
 * Podpisy Schnorra na krzywej secp256k1 (BIP-340), których wymagają przekaźniki Nostr.
 * Klucz jest jednorazowy, na czas pobytu w pokoju, i niczego poza nim nie chroni.
 * Liczby to 8 słów po 32 bity, od najmłodszego.
 */
internal object Schnorr {
    private fun number(hex:String)=IntArray(8) { hex.substring(56-8*it,64-8*it).toUInt(16).toInt() }
    private fun number(b:ByteArray)=number(b.hex())
    private fun bytes(n:IntArray)=ByteArray(32) { (n[7-it/4] ushr 24-8*(it%4)).toByte() }
    private val prime=number("fffffffffffffffffffffffffffffffffffffffffffffffffffffffefffffc2f")
    private val order=number("fffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364141")
    private val gx=number("79be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798")
    private val gy=number("483ada7726a3c4655da4fbfc0e1108a8fd17b448a68554199c47d08ffb10d4b8")
    private val one=IntArray(8).also { it[0]=1 }
    private const val low=0xFFFFFFFFL

    private fun less(a:IntArray,b:IntArray):Boolean { for(i in 7 downTo 0) if(a[i]!=b[i]) return a[i].toUInt()<b[i].toUInt(); return false }
    private fun zero(a:IntArray)=a.all { it==0 }
    /** a-b bez reszty, z zawinięciem do 256 bitów. */
    private fun take(a:IntArray,b:IntArray):IntArray { var c=0L; return IntArray(8) { c+=(a[it].toLong() and low)-(b[it].toLong() and low); val v=c.toInt(); c=c shr 32; v } }
    private fun plus(a:IntArray,b:IntArray,m:IntArray):IntArray {
        var c=0L
        val s=IntArray(8) { c+=(a[it].toLong() and low)+(b[it].toLong() and low); val v=c.toInt(); c=c ushr 32; v }
        return if(c!=0L || !less(s,m)) take(s,m) else s
    }
    private fun minus(a:IntArray,b:IntArray,m:IntArray)=if(less(a,b)) take(a,take(b,m)) else take(a,b)
    private fun wide(a:IntArray,b:IntArray):IntArray {
        val r=IntArray(16)
        for(i in 0..7) {
            var c=0UL
            val x=a[i].toUInt().toULong()
            for(j in 0..7) { c+=x*b[j].toUInt().toULong()+r[i+j].toUInt().toULong(); r[i+j]=c.toInt(); c=c shr 32 }
            r[i+8]=c.toInt()
        }
        return r
    }
    /** Mnożenie modulo p. 2^256 to to samo co 2^32+977, więc górna połowa wraca do dolnej. */
    private fun times(a:IntArray,b:IntArray):IntArray {
        val r=wide(a,b)
        var c=0UL
        val s=IntArray(8)
        for(i in 0..7) {
            c+=r[i].toUInt().toULong()+r[i+8].toUInt().toULong()*977UL+(if(i>0) r[i+7].toUInt().toULong() else 0UL)
            s[i]=c.toInt(); c=c shr 32
        }
        c+=r[15].toUInt().toULong()
        // Nadmiar ma najwyżej 34 bity, więc drugie zawinięcie już wystarcza.
        while(c!=0UL) {
            val extra=c
            var d=0UL
            val lo=(extra and 0xFFFFFFFFUL); val hi=extra shr 32
            for(i in 0..7) {
                d+=s[i].toUInt().toULong()+when(i) { 0 -> lo*977UL; 1 -> lo+hi*977UL; 2 -> hi; else -> 0UL }
                s[i]=d.toInt(); d=d shr 32
            }
            c=d
        }
        return if(less(s,prime)) s else take(s,prime)
    }
    /** Mnożenie modulo rząd krzywej, zwykłym dzieleniem pisemnym. Potrzebne raz na podpis. */
    private fun timesOrder(a:IntArray,b:IntArray):IntArray {
        val r=wide(a,b)
        var m=IntArray(8)
        for(i in 511 downTo 0) {
            val top=m[7]<0
            var carry=(r[i/32] ushr (i%32)) and 1
            m=IntArray(8) { val v=(m[it] shl 1) or carry; carry=m[it] ushr 31; v }
            if(top || !less(m,order)) m=take(m,order)
        }
        return m
    }
    private fun power(a:IntArray,e:IntArray):IntArray { var r=one; for(i in 255 downTo 0) { r=times(r,r); if((e[i/32] ushr (i%32)) and 1==1) r=times(r,a) }; return r }

    /** Punkt we współrzędnych Jacobiego. Z równe zero oznacza nieskończoność. */
    private class Spot(val x:IntArray,val y:IntArray,val z:IntArray)
    private fun twice(p:Spot):Spot {
        if(zero(p.z)) return p
        val yy=times(p.y,p.y)
        val s=times(p.x,yy).let { plus(it,it,prime) }.let { plus(it,it,prime) }
        val xx=times(p.x,p.x)
        val m=plus(plus(xx,xx,prime),xx,prime)
        val x=minus(times(m,m),plus(s,s,prime),prime)
        var e=times(yy,yy); repeat(3) { e=plus(e,e,prime) }
        val yz=times(p.y,p.z)
        return Spot(x,minus(times(m,minus(s,x,prime)),e,prime),plus(yz,yz,prime))
    }
    private fun add(p:Spot,q:Spot):Spot {
        if(zero(p.z)) return q
        if(zero(q.z)) return p
        val pz=times(p.z,p.z); val qz=times(q.z,q.z)
        val a=times(p.x,qz); val b=times(q.x,pz)
        val c=times(p.y,times(qz,q.z)); val d=times(q.y,times(pz,p.z))
        val h=minus(b,a,prime); val r=minus(d,c,prime)
        if(zero(h)) return if(zero(r)) twice(p) else Spot(one,one,IntArray(8))
        val hh=times(h,h); val hhh=times(h,hh); val v=times(a,hh)
        val x=minus(minus(times(r,r),hhh,prime),plus(v,v,prime),prime)
        return Spot(x,minus(times(r,minus(v,x,prime)),times(c,hhh),prime),times(times(p.z,q.z),h))
    }
    /** Mnoży punkt podstawowy i oddaje zwykłe współrzędne. */
    private fun base(k:IntArray):Pair<IntArray,IntArray> {
        var r=Spot(one,one,IntArray(8))
        val g=Spot(gx,gy,one)
        for(i in 255 downTo 0) { r=twice(r); if((k[i/32] ushr (i%32)) and 1==1) r=add(r,g) }
        val back=power(r.z,take(prime,IntArray(8).also { it[0]=2 }))
        val square=times(back,back)
        return times(r.x,square) to times(r.y,times(square,back))
    }
    private fun even(y:IntArray)=y[0] and 1==0
    private fun tagged(tag:String,data:ByteArray)=sha256(tag.encodeToByteArray()).let { sha256(it+it+data) }
    private fun valid(k:IntArray)=!zero(k) && less(k,order)

    fun secret():ByteArray { while(true) { val k=chance(); if(valid(number(k))) return k } }
    fun public(secret:ByteArray)=bytes(base(number(secret)).first)
    fun sign(secret:ByteArray,message:ByteArray,extra:ByteArray=chance()):ByteArray {
        val (px,py)=base(number(secret))
        val d=number(secret).let { if(even(py)) it else take(order,it) }
        val mask=tagged("BIP0340/aux",extra)
        val t=bytes(d).let { b -> ByteArray(32) { (b[it].toInt() xor mask[it].toInt()).toByte() } }
        fun mod(b:ByteArray)=number(b).let { if(less(it,order)) it else take(it,order) }
        val k0=mod(tagged("BIP0340/nonce",t+bytes(px)+message))
        val (rx,ry)=base(k0)
        val k=if(even(ry)) k0 else take(order,k0)
        val e=mod(tagged("BIP0340/challenge",bytes(rx)+bytes(px)+message))
        return bytes(rx)+bytes(plus(k,timesOrder(e,d),order))
    }
}
