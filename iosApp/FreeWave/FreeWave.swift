import SwiftUI
import PhotosUI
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
    /// Pliki leżą w Documents/Music. Biblioteka pamięta samą nazwę, bo ścieżka aplikacji zmienia się po aktualizacji.
    static var folder: URL {
        let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("Music", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder
    }
    static var pictures: URL {
        let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("Covers", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder
    }
    @Published var choosingImage = false
    func chooseImage() { choosingImage = true }
    func image(name: String) -> Data? { try? Data(contentsOf: Player.pictures.appendingPathComponent(name)) }
    func dropImage(name: String) { try? FileManager.default.removeItem(at: Player.pictures.appendingPathComponent(name)) }
    /// Zmniejsza zdjęcie, żeby okładka nie zajmowała kilkunastu megabajtów.
    static func keep(_ data: Data) -> String? {
        guard let source = UIImage(data: data), source.size.width > 0, source.size.height > 0 else { return nil }
        let scale = min(1, 1000 / min(source.size.width, source.size.height))
        let size = CGSize(width: source.size.width * scale, height: source.size.height * scale)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let small = UIGraphicsImageRenderer(size: size, format: format).jpegData(withCompressionQuality: 0.88) { _ in
            source.draw(in: CGRect(origin: .zero, size: size))
        }
        let name = UUID().uuidString + ".jpg"
        do { try small.write(to: pictures.appendingPathComponent(name)); return name } catch { return nil }
    }
    static func tags(_ file: URL) -> [AVMetadataItem] { AVURLAsset(url: file).commonMetadata }
    static func text(_ items: [AVMetadataItem], _ id: AVMetadataIdentifier) -> String? {
        AVMetadataItem.metadataItems(from: items, filteredByIdentifier: id).first?.stringValue
    }
    func cover(url: String) -> Data? {
        let items = Player.tags(Player.folder.appendingPathComponent(url))
        return AVMetadataItem.metadataItems(from: items, filteredByIdentifier: .commonIdentifierArtwork).first?.dataValue
    }
    func stop() { player?.stop(); player = nil; ended = false }
    func start(url: String) {
        player?.stop()
        player = nil
        ended = false
        failed = true
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback)
            let p = try AVAudioPlayer(contentsOf: Player.folder.appendingPathComponent(url))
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
    @State private var photo: PhotosPickerItem?
    var body: some View {
        Group {
            if let bridge { Root(bridge: bridge).ignoresSafeArea() }
            else { ProgressView().onAppear { bridge = AppleBridge(native: player) } }
        }.sheet(item: $player.video) { clip in
            VStack(spacing: 12) {
                HStack {
                    Text("YouTube").font(.headline)
                    Spacer()
                    Button("Gotowe") { player.video = nil }.fontWeight(.semibold)
                }.padding(.horizontal, 20)
                YouTubeView(id: clip.id)
            }
            .padding(.top, 18)
            .background(Color("AccentBackground").ignoresSafeArea())
            .tint(Color("AccentColor"))
        }
        .photosPicker(isPresented: $player.choosingImage, selection: $photo, matching: .images)
        .onChange(of: photo) { item in
            guard let item else { return }
            photo = nil
            Task { @MainActor in
                guard let data = try? await item.loadTransferable(type: Data.self), let name = Player.keep(data) else { return }
                bridge?.imageChosen(name: name)
            }
        }
        .fileImporter(isPresented: $player.importing, allowedContentTypes: [.audio], allowsMultipleSelection: true) { result in
            guard let urls = try? result.get() else { return }
            for url in urls {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let file = UUID().uuidString + "." + url.pathExtension
                let destination = Player.folder.appendingPathComponent(file)
                do {
                    try FileManager.default.copyItem(at: url, to: destination)
                    let items = Player.tags(destination)
                    bridge?.imported(name: url.lastPathComponent, url: file,
                                     title: Player.text(items, .commonIdentifierTitle),
                                     artist: Player.text(items, .commonIdentifierArtist),
                                     album: Player.text(items, .commonIdentifierAlbumName))
                } catch { player.failed = true }
            }
        }
    }
}
@main struct FreeWaveApp: App {
    var body: some Scene { WindowGroup { Content().preferredColorScheme(.dark) } }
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
