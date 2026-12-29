// Przepuszcza trzy tony przez filtry z Equalizer.swift i mierzy, o ile każdy się zmienił.
// Uruchamia to build.yml na Macu: swiftc iosApp/FreeWave/Equalizer.swift .github/tests/tones.swift -parse-as-library
import AVFoundation

let rate = 44100.0
let tones = [64.0, 1000.0, 8000.0]

func write(_ file: URL) throws {
    let format = AVAudioFormat(standardFormatWithSampleRate: rate, channels: 2)!
    let sound = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(rate * 3))!
    sound.frameLength = sound.frameCapacity
    for channel in 0..<2 { for i in 0..<Int(sound.frameLength) {
        sound.floatChannelData![channel][i] = Float(tones.reduce(0) { $0 + 0.1 * sin(2 * .pi * $1 * Double(i) / rate) })
    } }
    try AVAudioFile(forWriting: file, settings: format.settings).write(from: sound)
}

/// Głośność każdego tonu w obu kanałach, po pierwszej sekundzie.
func measure(_ file: URL, _ equalizer: Equalizer?) async throws -> [[Double]] {
    let asset = AVURLAsset(url: file)
    let track = try await asset.loadTracks(withMediaType: .audio)[0]
    let reader = try AVAssetReader(asset: asset)
    let output = AVAssetReaderAudioMixOutput(audioTracks: [track], audioSettings: [
        AVFormatIDKey: kAudioFormatLinearPCM, AVLinearPCMBitDepthKey: 32, AVLinearPCMIsFloatKey: true,
        AVLinearPCMIsBigEndianKey: false, AVLinearPCMIsNonInterleaved: false, AVNumberOfChannelsKey: 2, AVSampleRateKey: rate])
    output.audioMix = equalizer?.mix(for: track)
    reader.add(output)
    reader.startReading()
    var samples: [Float] = []
    while let part = output.copyNextSampleBuffer(), let block = CMSampleBufferGetDataBuffer(part) {
        var some = [Float](repeating: 0, count: CMBlockBufferGetDataLength(block) / 4)
        CMBlockBufferCopyDataBytes(block, atOffset: 0, dataLength: some.count * 4, destination: &some)
        samples += some
    }
    guard reader.status == .completed, samples.count > Int(rate) * 5 else { fatalError("odczyt: \(String(describing: reader.error)), próbek \(samples.count)") }
    return (0..<2).map { channel in tones.map { tone in
        var a = 0.0, b = 0.0
        for i in Int(rate)..<Int(rate * 2) {
            let x = Double(samples[i * 2 + channel]), w = 2 * Double.pi * tone * Double(i) / rate
            a += x * cos(w); b += x * sin(w)
        }
        return 20 * log10(2 * (a * a + b * b).squareRoot() / rate)
    } }
}

@main struct Check {
    static func main() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("tony.wav")
        try write(file)
        let before = try await measure(file, nil)
        var wrong = 0
        for (name, gains, expected) in [
            ("bas w górę, środek w dół", [0, 6, 0, 0, 0, -12, 0, 0, 0, 0], [6.0, -12, 0]),
            ("płasko", [Double](repeating: 0, count: 10), [0.0, 0, 0]),
            ("wyłączony", [], [0.0, 0, 0])] as [(String, [Double], [Double])] {
            let equalizer = Equalizer()
            equalizer.set(gains)
            let after = try await measure(file, equalizer)
            for channel in 0..<2 {
                let change = zip(after[channel], before[channel]).map { ($0 - $1) }
                let fine = zip(change, expected).allSatisfy { abs($0 - $1) < 0.6 }
                if !fine { wrong += 1 }
                print("::\(fine ? "notice" : "error") title=korektor::\(name), kanał \(channel): " + change.map { String(format: "%.2f dB", $0) }.joined(separator: ", "))
            }
        }
        exit(wrong == 0 ? 0 : 1)
    }
}
