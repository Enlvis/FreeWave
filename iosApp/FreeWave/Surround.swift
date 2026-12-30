import AVFoundation

/// Miejsce głośnika. Kolejność jest taka jak w Surround.kt i w plikach WAV.
enum Seat: Int {
    case left, right, center, bass, backLeft, backRight, sideLeft, sideRight, none

    private init(_ label: AudioChannelLabel) {
        switch label {
        case kAudioChannelLabel_Left: self = .left
        case kAudioChannelLabel_Right: self = .right
        case kAudioChannelLabel_Center, kAudioChannelLabel_Mono: self = .center
        case kAudioChannelLabel_LFEScreen: self = .bass
        // W 5.1 to jedyna tylna para. W 7.1 stoi po bokach, co poprawia order.
        case kAudioChannelLabel_LeftSurround: self = .backLeft
        case kAudioChannelLabel_RightSurround: self = .backRight
        case kAudioChannelLabel_RearSurroundLeft: self = .backLeft
        case kAudioChannelLabel_RearSurroundRight: self = .backRight
        case kAudioChannelLabel_LeftSurroundDirect, kAudioChannelLabel_LeftSideSurround: self = .sideLeft
        case kAudioChannelLabel_RightSurroundDirect, kAudioChannelLabel_RightSideSurround: self = .sideRight
        default: self = .none
        }
    }

    /// Kolejność kanałów z opisu pliku. AAC trzyma środkowy głośnik na początku, a WAV na trzecim miejscu.
    static func order(_ format: CMFormatDescription?) -> [Seat] {
        guard let format, let count = CMAudioFormatDescriptionGetStreamBasicDescription(format)?.pointee.mChannelsPerFrame else { return [] }
        var size = 0
        if let layout = CMAudioFormatDescriptionGetChannelLayout(format, sizeOut: &size), let seats = read(layout, Int(count)) { return seats }
        return usual(Int(count))
    }
    static func usual(_ count: Int) -> [Seat] {
        switch count {
        case 1: return [.center]
        case 4: return [.left, .right, .backLeft, .backRight]
        case 5: return [.left, .right, .center, .backLeft, .backRight]
        default: return (0..<count).map { Seat(rawValue: $0) ?? .none }
        }
    }
    private static func read(_ layout: UnsafePointer<AudioChannelLayout>, _ count: Int) -> [Seat]? {
        var labels: [AudioChannelLabel] = []
        func collect(_ from: UnsafePointer<AudioChannelLayout>) {
            let start = UnsafeRawPointer(from).advanced(by: MemoryLayout<AudioChannelLayout>.offset(of: \.mChannelDescriptions)!)
            let all = start.assumingMemoryBound(to: AudioChannelDescription.self)
            labels = (0..<Int(from.pointee.mNumberChannelDescriptions)).map { all[$0].mChannelLabel }
        }
        /// Krótki zapis układu, na przykład "5.1", rozwija system.
        func expand(_ property: AudioFormatPropertyID, _ value: UInt32) {
            var value = value
            var size: UInt32 = 0
            guard AudioFormatGetPropertyInfo(property, 4, &value, &size) == noErr, size >= 12 else { return }
            let room = UnsafeMutableRawPointer.allocate(byteCount: Int(size), alignment: 8)
            defer { room.deallocate() }
            guard AudioFormatGetProperty(property, 4, &value, &size, room) == noErr else { return }
            collect(UnsafePointer(room.assumingMemoryBound(to: AudioChannelLayout.self)))
        }
        switch layout.pointee.mChannelLayoutTag {
        case kAudioChannelLayoutTag_UseChannelDescriptions: collect(layout)
        case kAudioChannelLayoutTag_UseChannelBitmap: expand(kAudioFormatProperty_ChannelLayoutForBitmap, layout.pointee.mChannelBitmap.rawValue)
        default: expand(kAudioFormatProperty_ChannelLayoutForTag, layout.pointee.mChannelLayoutTag)
        }
        guard labels.count == count else { return nil }
        let rear = labels.contains(kAudioChannelLabel_RearSurroundLeft)
        var seats = labels.map { label -> Seat in
            if rear, label == kAudioChannelLabel_LeftSurround { return .sideLeft }
            if rear, label == kAudioChannelLabel_RightSurround { return .sideRight }
            return Seat(label)
        }
        // Niektóre pliki 5.1 nazywają tylną parę boczną.
        if !seats.contains(.backLeft), !seats.contains(.backRight) { seats = seats.map { $0 == .sideLeft ? .backLeft : $0 == .sideRight ? .backRight : $0 } }
        return seats.contains(.left) && seats.contains(.right) || count == 1 ? seats : nil
    }
}

/// Pamięć filtrów. Przydzielona z góry, bo w wątku dźwięku nie wolno o nią prosić.
private final class Line {
    let data: UnsafeMutablePointer<Float>
    let count: Int
    var at = 0
    init(_ length: Int) { count = length + 1; data = .allocate(capacity: count); data.initialize(repeating: 0, count: count) }
    deinit { data.deallocate() }
    func clear() { data.update(repeating: 0, count: count); at = 0 }
    @inline(__always) func step(_ x: Float) -> Float { data[at] = x; at = at + 1 == count ? 0 : at + 1; return data[at] }
}
private struct Low {
    let part: Float
    var last: Float = 0
    init(_ hertz: Double, _ rate: Double) { part = Float(1 - exp(-2 * Double.pi * hertz / rate)) }
    @inline(__always) mutating func step(_ x: Float) -> Float { last += part * (x - last); return last }
}
private struct Blur {
    let line: Line
    var back: Float = 0
    init(_ length: Int) { line = Line(length) }
    @inline(__always) mutating func step(_ x: Float) -> Float { let y = back - 0.5 * x; back = line.step(x + 0.5 * y); return y }
    mutating func clear() { line.clear(); back = 0 }
}
private let radius = 0.0875
private struct Ear {
    let b0: Float, b1: Float, a1: Float
    let way: Line
    var x1: Float = 0, y1: Float = 0
    init(_ degrees: Double, _ rate: Double) {
        let travel = radius / 343, angle = degrees * .pi / 180
        way = Line(Int(((travel + (angle < .pi / 2 ? -travel * cos(angle) : travel * (angle - .pi / 2))) * rate).rounded()))
        func shade(_ degrees: Double) -> Double { 1.05 + 0.95 * cos(degrees / 150 * .pi) }
        let k = rate / (343 / radius), own = shade(degrees) * k, front = shade(90) * k
        b0 = Float((1 + own) / (1 + front)); b1 = Float((1 - own) / (1 + front)); a1 = Float((1 - front) / (1 + front))
    }
    @inline(__always) mutating func step(_ input: Float) -> Float {
        let x = way.step(input), y = b0 * x + b1 * x1 - a1 * y1
        x1 = x; y1 = y
        return y
    }
    mutating func clear() { way.clear(); x1 = 0; y1 = 0 }
}
private struct Spot {
    var left: Ear, right: Ear, hidden: Low
    let back: Bool
    init(_ degrees: Double, _ rate: Double) {
        func turn(_ to: Double) -> Double { let a = abs(degrees - to); return a > 180 ? 360 - a : a }
        left = Ear(turn(-90), rate); right = Ear(turn(90), rate); hidden = Low(4500, rate); back = abs(degrees) > 90
    }
    @inline(__always) mutating func step(_ input: Float) -> (Float, Float) {
        var x = input
        if back { let low = hidden.step(input); x = low + 0.55 * (input - low) }
        return (left.step(x), right.step(x))
    }
    mutating func clear() { left.clear(); right.clear(); hidden.last = 0 }
}
private struct Echo {
    let line: Line
    let keep: Float
    var soft: Low
    var out: Float = 0
    init(_ time: Double, _ rate: Double) { line = Line(Int((time * rate).rounded())); keep = Float(pow(10, -3 * time / 0.32)); soft = Low(4200, rate) }
    @inline(__always) mutating func step(_ x: Float) { out = keep * soft.step(line.step(x)) }
    mutating func clear() { line.clear(); soft.last = 0; out = 0 }
}

/// Dźwięk przestrzenny dla słuchawek, przepisany z Surround.kt. Wynik trafia do lewego i prawego kanału, a reszta milknie.
final class Surround {
    private let rate: Double
    private let count: Int
    private let place: UnsafeMutablePointer<Int>
    private let bus = UnsafeMutablePointer<Float>.allocate(capacity: 9)
    private let outLeft: Int, outRight: Int
    private let slow: Float, calm: Float
    private var ll: Float = 0, rr: Float = 0, lr: Float = 0, peak: Float = 0
    private let farLeft: Line, farRight: Line, wait: Line
    private var blurLeft: (Blur, Blur), blurRight: (Blur, Blur)
    private var roofLeft: Low, roofRight: Low, floorLeft: Low, floorRight: Low
    private var frontLeft: Spot, frontRight: Spot, backLeft: Spot, backRight: Spot, sideLeft: Spot, sideRight: Spot
    private var one: Echo, two: Echo, three: Echo, four: Echo
    private var bassLeft: Low, bassRight: Low

    init(rate: Double, channels: Int, seats: [Seat]) {
        self.rate = rate
        count = min(channels, 8)
        let known = seats.count == channels ? seats : Seat.usual(channels)
        place = .allocate(capacity: 8)
        for i in 0..<8 { place[i] = i < known.count ? known[i].rawValue : 8 }
        bus.initialize(repeating: 0, count: 9)
        outLeft = known.firstIndex(of: .left) ?? 0
        outRight = known.firstIndex(of: .right) ?? min(1, max(channels - 1, 0))
        slow = Float(1 - exp(-1 / (0.06 * rate))); calm = Float(exp(-1 / (0.12 * rate)))
        func length(_ time: Double) -> Int { Int(time * rate) }
        farLeft = Line(length(0.0119)); farRight = Line(length(0.0147)); wait = Line(Int((radius / 343 * rate).rounded()))
        blurLeft = (Blur(length(0.0053)), Blur(length(0.0017))); blurRight = (Blur(length(0.0047)), Blur(length(0.0021)))
        roofLeft = Low(9000, rate); roofRight = Low(9000, rate); floorLeft = Low(120, rate); floorRight = Low(120, rate)
        let rear = channels == 8 ? 145.0 : 110.0
        frontLeft = Spot(-30, rate); frontRight = Spot(30, rate); backLeft = Spot(-rear, rate); backRight = Spot(rear, rate); sideLeft = Spot(-90, rate); sideRight = Spot(90, rate)
        one = Echo(0.0231, rate); two = Echo(0.0297, rate); three = Echo(0.0371, rate); four = Echo(0.0437, rate)
        bassLeft = Low(220, rate); bassRight = Low(220, rate)
    }
    deinit { place.deallocate(); bus.deallocate() }

    func clear() {
        ll = 0; rr = 0; lr = 0; peak = 0
        farLeft.clear(); farRight.clear(); wait.clear()
        blurLeft.0.clear(); blurLeft.1.clear(); blurRight.0.clear(); blurRight.1.clear()
        roofLeft.last = 0; roofRight.last = 0; floorLeft.last = 0; floorRight.last = 0; bassLeft.last = 0; bassRight.last = 0
        frontLeft.clear(); frontRight.clear(); backLeft.clear(); backRight.clear(); sideLeft.clear(); sideRight.clear()
        one.clear(); two.clear(); three.clear(); four.clear()
    }

    /// Kanały mogą leżeć w jednym buforze na zmianę albo każdy w swoim.
    func run(_ list: UnsafeMutablePointer<AudioBufferList>, _ frames: Int, _ depth: Int) {
        let buffers = UnsafeMutableAudioBufferListPointer(list)
        guard count >= 2, let first = buffers.first else { return }
        let together = Int(first.mNumberChannels) >= count
        guard together || buffers.count >= count else { return }
        let step = together ? Int(first.mNumberChannels) : 1
        // Adresy kanałów bez tablicy, bo ta prosiłaby o pamięć.
        withUnsafeTemporaryAllocation(of: UnsafeMutablePointer<Float>.self, capacity: 8) { data in
            var ready = frames
            for c in 0..<count {
                let buffer = buffers[together ? 0 : c]
                guard let start = buffer.mData?.assumingMemoryBound(to: Float.self) else { return }
                data[c] = start + (together ? c : 0)
                ready = min(ready, Int(buffer.mDataByteSize) / (4 * step))
            }
            var i = 0
            for _ in 0..<ready {
                let (l, r) = count == 2 ? stereo(data[0][i], data[1][i], depth) : full(data, i, depth)
                if count > 2 { for c in 0..<count { data[c][i] = 0 } }
                peak = max(peak * calm, abs(l), abs(r))
                let less = peak > 0.98 ? 0.98 / peak : 1
                data[outLeft][i] = l * less; data[outRight][i] = r * less
                i += step
            }
        }
    }

    private static let quiet: Float = 1e-15
    @inline(__always) private func stereo(_ l: Float, _ r: Float, _ depth: Int) -> (Float, Float) {
        ll += slow * (l * l - ll); rr += slow * (r * r - rr); lr += slow * (l * r - lr)
        let same = min(max(2 * lr / (ll + rr + 1e-9), 0), 1)
        let mid = (l + r) * 0.5 * same * 0.95
        let rear: Float = (depth == 0 ? 0.45 : depth == 1 ? 0.8 : 1.15) * 0.65
        let a = (l - min(max(lr / (rr + 1e-9), -1), 1) * r) * rear
        let b = (r - min(max(lr / (ll + 1e-9), -1), 1) * l) * rear
        let x = blurLeft.1.step(blurLeft.0.step(farLeft.step(roofLeft.step(a - floorLeft.step(a)))))
        let y = blurRight.1.step(blurRight.0.step(farRight.step(roofRight.step(b - floorRight.step(b)))))
        let half = mid * 0.70710677
        return wear(l - mid, r - mid, wait.step(mid), half, x, y, 0, 0, depth)
    }
    @inline(__always) private func full(_ data: UnsafeMutableBufferPointer<UnsafeMutablePointer<Float>>, _ i: Int, _ depth: Int) -> (Float, Float) {
        for c in 0..<9 { bus[c] = 0 }
        for c in 0..<count { bus[place[c]] = data[c][i] }
        return wear(bus[0], bus[1], wait.step(bus[2] * 0.7 + bus[3]), bus[2] * 0.5, bus[4], bus[5], bus[6], bus[7], depth)
    }
    /// [middle] trafia prosto do obu uszu, a [voice] to część środka dla pogłosu.
    @inline(__always) private func wear(_ fl: Float, _ fr: Float, _ middle: Float, _ voice: Float, _ bl: Float, _ br: Float, _ sl: Float, _ sr: Float, _ depth: Int) -> (Float, Float) {
        let quiet = Surround.quiet
        let a = frontLeft.step(fl + quiet), b = frontRight.step(fr + quiet), c = backLeft.step(bl + quiet), d = backRight.step(br + quiet)
        var l = middle + 0.5 * (a.0 + b.0 + c.0 + d.0), r = middle + 0.5 * (a.1 + b.1 + c.1 + d.1)
        if count == 8 { let e = sideLeft.step(sl + quiet), f = sideRight.step(sr + quiet); l += 0.5 * (e.0 + f.0); r += 0.5 * (e.1 + f.1) }
        let inLeft = fl + voice + bl + sl + quiet, inRight = fr + voice + br + sr - quiet
        let high = inLeft - bassLeft.step(inLeft), other = inRight - bassRight.step(inRight)
        let half = (one.out + two.out + three.out + four.out) * 0.5
        one.step(high + half - one.out); two.step(other + half - two.out); three.step(high + half - three.out); four.step(other + half - four.out)
        let room: Float = depth == 0 ? 0.10 : depth == 1 ? 0.18 : 0.28
        l += (one.out - three.out) * room; r += (two.out - four.out) * room
        return (l, r)
    }
}
