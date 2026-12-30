import AVFoundation
import os

/// Korektor i dźwięk przestrzenny: dziesięć filtrów na każdy kanał, a za nimi Surround.swift. AVPlayer oddaje dźwięk tuż przed zagraniem, a my zmieniamy go w miejscu.
final class Equalizer {
    /// Te same pasma ma lista tones w Equalizer.kt.
    static let tones: [Double] = [32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]
    private var on = false
    private var wide = false
    /// Wątek dźwięku nie może czekać, więc gdy zamek jest zajęty, bierze ustawienia przy następnej porcji.
    fileprivate let wanted = OSAllocatedUnfairLock(uncheckedState: (gains: [Double](repeating: 0, count: Equalizer.tones.count), turn: 1, depth: -1))

    /// Pusta lista wyłącza korektor.
    func set(_ gains: [Double]) {
        on = gains.count == Equalizer.tones.count
        let next = on ? gains : [Double](repeating: 0, count: Equalizer.tones.count)
        wanted.withLockUnchecked { $0.gains = next; $0.turn += 1 }
    }

    /// Siła dźwięku przestrzennego: 0, 1 albo 2. Ujemna go wyłącza.
    func surround(_ depth: Int) {
        wide = depth >= 0
        wanted.withLockUnchecked { $0.depth = min(depth, 2); $0.turn += 1 }
    }

    /// Podpina filtry do utworu. Ścieżkę dźwięku z sieci widać dopiero po chwili, dlatego dzieje się to w tle.
    func attach(to item: AVPlayerItem) {
        guard on || wide, item.audioMix == nil else { return }
        Task { @MainActor [weak item, weak self] in
            guard let track = try? await item?.asset.loadTracks(withMediaType: .audio).first,
                  let self, let item, item.audioMix == nil else { return }
            let format = try? await track.load(.formatDescriptions).first
            guard item.audioMix == nil else { return }
            item.audioMix = self.mix(for: track, Seat.order(format))
        }
    }

    /// [seats] mówi, który kanał pliku jest którym głośnikiem.
    func mix(for track: AVAssetTrack, _ seats: [Seat]) -> AVAudioMix? {
        let filters = Unmanaged.passRetained(Filters(self, seats))
        var calls = MTAudioProcessingTapCallbacks(
            version: kMTAudioProcessingTapCallbacksVersion_0,
            clientInfo: filters.toOpaque(),
            init: { _, info, storage in storage.pointee = info },
            finalize: { tap in Unmanaged<Filters>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).release() },
            prepare: { tap, _, format in
                Unmanaged<Filters>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue().prepare(format.pointee)
            },
            unprepare: nil,
            process: { tap, frames, _, buffers, got, flags in
                guard MTAudioProcessingTapGetSourceAudio(tap, frames, buffers, flags, nil, got) == noErr else { return }
                Unmanaged<Filters>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue().run(buffers, got.pointee)
            })
        var tap: MTAudioProcessingTap?
        guard MTAudioProcessingTapCreate(kCFAllocatorDefault, &calls, kMTAudioProcessingTapCreationFlag_PreEffects, &tap) == noErr, let tap else {
            filters.release()
            return nil
        }
        let input = AVMutableAudioMixInputParameters(track: track)
        input.audioTapProcessor = tap
        let mix = AVMutableAudioMix()
        mix.inputParameters = [input]
        return mix
    }
}

/// Filtry jednego utworu. Pamięć jest przydzielona z góry, bo w wątku dźwięku nie wolno o nią prosić.
private final class Filters {
    private static let bands = Equalizer.tones.count
    private static let channels = 8
    private let source: Equalizer
    private let seats: [Seat]
    private var surround: Surround?
    private var depth = -1
    private var turn = 0
    private var rate = 44100.0
    private var ready = false
    private let used = UnsafeMutablePointer<Bool>.allocate(capacity: bands)
    /// b0, b1, b2, a1, a2 każdego filtra.
    private let shape = UnsafeMutablePointer<Double>.allocate(capacity: bands * 5)
    /// Dwie zapamiętane wartości na filtr w każdym kanale.
    private let memory = UnsafeMutablePointer<Double>.allocate(capacity: bands * channels * 2)

    init(_ source: Equalizer, _ seats: [Seat]) {
        self.source = source
        self.seats = seats
        used.initialize(repeating: false, count: Filters.bands)
        shape.initialize(repeating: 0, count: Filters.bands * 5)
        memory.initialize(repeating: 0, count: Filters.bands * Filters.channels * 2)
    }
    deinit { used.deallocate(); shape.deallocate(); memory.deallocate() }

    func prepare(_ format: AudioStreamBasicDescription) {
        ready = format.mFormatID == kAudioFormatLinearPCM && format.mFormatFlags & kAudioFormatFlagIsFloat != 0 && format.mBitsPerChannel == 32
        rate = format.mSampleRate
        turn = 0
        surround = Surround(rate: rate, channels: Int(format.mChannelsPerFrame), seats: seats)
        memory.update(repeating: 0, count: Filters.bands * Filters.channels * 2)
    }

    private func refresh() {
        _ = source.wanted.withLockIfAvailableUnchecked { now in
            guard now.turn != turn else { return }
            turn = now.turn
            if depth < 0, now.depth >= 0 { surround?.clear() }
            depth = now.depth
            for band in 0..<Filters.bands { build(band, now.gains[band]) }
        }
    }

    /// Filtr szczytowy z Audio EQ Cookbook, szeroki na oktawę.
    private func build(_ band: Int, _ gain: Double) {
        let tone = Equalizer.tones[band]
        let on = gain != 0 && tone < rate * 0.49
        if !on { for channel in 0..<Filters.channels { memory[(channel * Filters.bands + band) * 2] = 0; memory[(channel * Filters.bands + band) * 2 + 1] = 0 } }
        used[band] = on
        guard on else { return }
        let a = pow(10, gain / 40)
        let w = 2 * Double.pi * tone / rate
        let alpha = sin(w) / (2 * 1.41)
        let a0 = 1 + alpha / a
        let s = shape + band * 5
        s[0] = (1 + alpha * a) / a0
        s[1] = -2 * cos(w) / a0
        s[2] = (1 - alpha * a) / a0
        s[3] = s[1]
        s[4] = (1 - alpha / a) / a0
    }

    func run(_ list: UnsafeMutablePointer<AudioBufferList>, _ frames: CMItemCount) {
        guard ready, frames > 0 else { return }
        refresh()
        var channel = 0
        for buffer in UnsafeMutableAudioBufferListPointer(list) {
            let step = Int(buffer.mNumberChannels)
            guard let data = buffer.mData?.assumingMemoryBound(to: Float.self), step > 0 else { continue }
            let count = min(Int(frames), Int(buffer.mDataByteSize) / (4 * step))
            for first in 0..<step where channel < Filters.channels {
                for band in 0..<Filters.bands where used[band] {
                    let s = shape + band * 5
                    let m = memory + (channel * Filters.bands + band) * 2
                    var one = m[0], two = m[1]
                    var i = first
                    for _ in 0..<count {
                        let x = Double(data[i])
                        let y = s[0] * x + one
                        one = s[1] * x - s[3] * y + two
                        two = s[2] * x - s[4] * y
                        data[i] = Float(y)
                        i += step
                    }
                    m[0] = one; m[1] = two
                }
                channel += 1
            }
        }
        if depth >= 0 { surround?.run(list, Int(frames), depth) }
    }
}
