import SwiftUI
import WebKit
import Shared
import AVFoundation
import UniformTypeIdentifiers

final class Player: NSObject, ObservableObject, AppleAudio, AVAudioPlayerDelegate {
    @Published var video: Clip?
    func showVideo(id: String) {
        player?.pause()
        ended = false
        video = Clip(id: id)
    }
    @Published var importing = false
    private var player: AVAudioPlayer?
    private var gain: Float = 1
    func volume(level: Float) { gain = level; player?.volume = level }
    var playing: Bool { player?.isPlaying ?? false }
    var duration: Double { player?.duration ?? 0 }
    var time: Double { player?.currentTime ?? 0 }
    var ended = false
    var failed = false
    func choose() { importing = true }
    func start(url: String) {
        player?.stop()
        player = nil
        ended = false
        failed = true
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback)
            let p = try AVAudioPlayer(contentsOf: URL(fileURLWithPath: url))
            player = p
            p.delegate = self
            p.volume = gain
            failed = !p.play()
        } catch { failed = true }
    }
    func toggle() {
        if playing { player?.pause() } else { player?.play() }
    }
    func seek(seconds: Double) { ended = false; player?.currentTime = seconds }
    func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        ended = flag
        failed = !flag
    }
}

struct Root: UIViewControllerRepresentable {
    let bridge: AppleBridge
    func makeUIViewController(context: Context) -> UIViewController { bridge.controller() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

struct Content: View {
    @StateObject private var player = Player()
    @State private var bridge: AppleBridge?
    var body: some View {
        Group {
            if let bridge { Root(bridge: bridge).ignoresSafeArea() }
            else { ProgressView().onAppear { bridge = AppleBridge(native: player) } }
        }.sheet(item: $player.video) { clip in
            VStack {
                Button("Wróć do FreeWave") { player.video = nil }
                YouTubeView(id: clip.id)
            }.padding(.top)
        }.fileImporter(isPresented: $player.importing, allowedContentTypes: [.audio], allowsMultipleSelection: true) { result in
            guard let urls = try? result.get() else { return }
            for url in urls {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let destination = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathExtension(url.pathExtension)
                do {
                    try FileManager.default.copyItem(at: url, to: destination)
                    bridge?.imported(name: url.deletingPathExtension().lastPathComponent, url: destination.path)
                } catch { player.failed = true }
            }
        }
    }
}
@main struct FreeWaveApp: App {
    var body: some Scene { WindowGroup { Content() } }
}

struct Clip: Identifiable {
    let id: String
}

struct YouTubeView: UIViewRepresentable {
    let id: String
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.allowsPictureInPictureMediaPlayback = false
        let view = WKWebView(frame: .zero, configuration: config)
        guard let bundle = Bundle.main.bundleIdentifier,
              let url = URL(string: "https://www.youtube.com/embed/\(id)?playsinline=1") else { return view }
        var request = URLRequest(url: url)
        request.setValue("https://\(bundle)/", forHTTPHeaderField: "Referer")
        view.load(request)
        return view
    }
    func updateUIView(_ view: WKWebView, context: Context) {}
    static func dismantleUIView(_ view: WKWebView, coordinator: ()) {
        view.pauseAllMediaPlayback(completionHandler: nil)
        view.stopLoading()
    }
}
