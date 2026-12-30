import SwiftUI
import PhotosUI
import WebKit
import Shared
import AVFoundation
import AVKit
import UniformTypeIdentifiers

final class Player: NSObject, ObservableObject, AppleAudio, UIDocumentPickerDelegate {
    weak var bridge: AppleBridge?
    /// Jedno okno plików naraz: do zapisu kopii albo do otwarcia kopii i playlisty.
    private var exporting = false
    private func show(_ picker: UIDocumentPickerViewController) {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        guard var top = scene?.windows.first(where: \.isKeyWindow)?.rootViewController else { return }
        while let next = top.presentedViewController { top = next }
        picker.delegate = self
        top.present(picker, animated: true)
    }
    func saveFile(name: String, text: String) {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        do { try Data(text.utf8).write(to: file) } catch { bridge?.saved(ok: false); return }
        exporting = true
        show(UIDocumentPickerViewController(forExporting: [file], asCopy: true))
    }
    func openFile() {
        exporting = false
        show(UIDocumentPickerViewController(forOpeningContentTypes: [.item], asCopy: true))
    }
    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        if exporting { bridge?.saved(ok: true) }
        else if let file = urls.first { bridge?.opened(name: file.lastPathComponent, data: try? Data(contentsOf: file)) }
    }
    private let equalizer = Equalizer()
    func equalize(gains: [KotlinFloat]) {
        equalizer.set(gains.map { $0.doubleValue })
        if let item = player?.currentItem { equalizer.attach(to: item) }
    }
    /// Siła dźwięku przestrzennego albo nic, gdy jest wyłączony.
    private var depth: Int?
    private var listening: NSObjectProtocol?
    func surround(on: Bool, depth: Int32) {
        self.depth = on ? Int(depth) : nil
        if on, listening == nil {
            listening = NotificationCenter.default.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] _ in self?.wrap() }
        }
        wrap()
    }
    /// AirPods i inne słuchawki Apple mają własny dźwięk przestrzenny, który działa też na muzyce z SoundCloud. Dla pozostałych liczymy go sami.
    /// Głośników nie ruszamy, a nagrania 5.1 idą na AirPlay i HDMI bez zmian.
    private func wrap() {
        let outputs = AVAudioSession.sharedInstance().currentRoute.outputs
        let worn = outputs.contains { [.headphones, .bluetoothA2DP, .bluetoothLE, .usbAudio].contains($0.portType) }
        let ready = outputs.contains { $0.isSpatialAudioEnabled }
        equalizer.surround(worn && !ready ? depth ?? -1 : -1)
        guard let item = player?.currentItem else { return }
        spread(item)
        equalizer.attach(to: item)
    }
    private func spread(_ item: AVPlayerItem) {
        item.allowedAudioSpatializationFormats = depth == nil ? usual : .monoStereoAndMultichannel
    }
    /// To, na co system pozwala sam z siebie.
    private let usual = AVPlayerItem(asset: AVMutableComposition()).allowedAudioSpatializationFormats
    @Published var video: Clip?
    /// Oficjalne odtwarzacze YouTube i SoundCloud. Innych adresów nie otwieramy.
    func showPage(address: String) {
        guard let url = URL(string: address), url.scheme == "https",
              ["www.youtube.com", "w.soundcloud.com"].contains(url.host ?? "") else { return }
        player?.pause()
        video = Clip(url: url)
    }
    /// Tytuł przycisku zamykającego okno logowania SoundCloud. Brak oznacza, że okna nie ma.
    @Published var login: Entrance?
    func showLogin(close: String) { login = Entrance(close: close) }
    /// System nie ma polecenia otwierającego okno AirPlay, więc naciskamy jego przycisk za użytkownika.
    private lazy var routes = AVRoutePickerView(frame: CGRect(x: -80, y: -80, width: 44, height: 44))
    func showRoutes() {
        if routes.superview == nil {
            let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
            scene?.windows.first?.addSubview(routes)
        }
        routes.subviews.compactMap { $0 as? UIButton }.first?.sendActions(for: .touchUpInside)
    }
    var route: String {
        AVAudioSession.sharedInstance().currentRoute.outputs.first { $0.portType == .airPlay }?.portName ?? ""
    }
    @Published var importing = false
    private var player: AVPlayer?
    private var finish: NSObjectProtocol?
    private var gain: Float = 1
    func volume(level: Float) { gain = level; player?.volume = level }
    var playing: Bool { player.map { $0.timeControlStatus != .paused } ?? false }
    var loading: Bool { player?.timeControlStatus == .waitingToPlayAtSpecifiedRate && !failed }
    var duration: Double { finite(player?.currentItem?.duration.seconds) }
    var time: Double { finite(player?.currentTime().seconds) }
    private func finite(_ value: Double?) -> Double { value.flatMap { $0.isFinite ? $0 : nil } ?? 0 }
    var ended = false
    private var broken = false
    var failed: Bool { broken || player?.currentItem?.status == .failed }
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
    func putImage(name: String, data: Data) { try? data.write(to: Player.pictures.appendingPathComponent(name)) }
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
    func stop() {
        player?.pause()
        player = nil
        ended = false
        broken = false
        if let finish { NotificationCenter.default.removeObserver(finish) }
        finish = nil
    }
    /// Utwory z sieci mają pełny adres https, a pliki z biblioteki samą nazwę.
    func start(url: String) {
        stop()
        guard let source = url.hasPrefix("https://") ? URL(string: url) : Player.folder.appendingPathComponent(url) else { broken = true; return }
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback)
            try AVAudioSession.sharedInstance().setSupportsMultichannelContent(true)
            try AVAudioSession.sharedInstance().setActive(true)
        } catch { broken = true; return }
        let item = AVPlayerItem(url: source)
        finish = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            self?.ended = true
        }
        if depth != nil { spread(item) }
        equalizer.attach(to: item)
        let p = AVPlayer(playerItem: item)
        p.volume = gain
        player = p
        p.play()
    }
    func toggle() {
        if playing { player?.pause() } else { player?.play() }
    }
    func seek(seconds: Double) {
        ended = false
        player?.seek(to: CMTime(seconds: seconds, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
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
            else { ProgressView().onAppear { bridge = AppleBridge(native: player); player.bridge = bridge } }
        }.sheet(item: $player.video) { clip in
            VStack(spacing: 12) {
                HStack {
                    Text(clip.url.host == "www.youtube.com" ? "YouTube" : "SoundCloud").font(.headline)
                    Spacer()
                    Button("Gotowe") { player.video = nil }.fontWeight(.semibold)
                }.padding(.horizontal, 20)
                WebPlayer(url: clip.url)
            }
            .padding(.top, 18)
            .background(Color("AccentBackground").ignoresSafeArea())
            .tint(Color("AccentColor"))
        }
        .sheet(item: $player.login) { entrance in
            VStack(spacing: 12) {
                HStack {
                    Text("SoundCloud").font(.headline)
                    Spacer()
                    Button(entrance.close) { player.login = nil }.fontWeight(.semibold)
                }.padding(.horizontal, 20)
                LoginPage { cookie in
                    guard bridge?.loggedIn(cookie: cookie) == true else { return false }
                    player.login = nil
                    return true
                }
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
                } catch { continue }
            }
        }
    }
}
@main struct FreeWaveApp: App {
    var body: some Scene { WindowGroup { Content().preferredColorScheme(.dark) } }
}

struct Clip: Identifiable {
    let url: URL
    var id: String { url.absoluteString }
}

struct Entrance: Identifiable {
    let close: String
    var id: String { close }
}

/// Logowanie na stronie SoundCloud, tak jak w MetroWave. Hasło zna tylko strona, a aplikacja bierze z niej ciasteczko sesji.
struct LoginPage: UIViewRepresentable {
    let found: (String) -> Bool
    func makeCoordinator() -> Guard { Guard(found: found) }
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        // Nic z tego okna nie zostaje po jego zamknięciu.
        config.websiteDataStore = .nonPersistent()
        let view = WKWebView(frame: .zero, configuration: config)
        view.navigationDelegate = context.coordinator
        view.load(URLRequest(url: URL(string: "https://soundcloud.com/signin")!))
        context.coordinator.watch(view)
        return view
    }
    func updateUIView(_ view: WKWebView, context: Context) {}
    static func dismantleUIView(_ view: WKWebView, coordinator: Guard) {
        coordinator.stop()
        view.stopLoading()
    }
    final class Guard: NSObject, WKNavigationDelegate {
        private static let hosts: Set<String> = ["soundcloud.com", "www.soundcloud.com", "m.soundcloud.com", "secure.soundcloud.com"]
        private let found: (String) -> Bool
        private var timer: Timer?
        init(found: @escaping (String) -> Bool) { self.found = found }
        func stop() { timer?.invalidate(); timer = nil }
        func watch(_ view: WKWebView) {
            timer = Timer.scheduledTimer(withTimeInterval: 0.7, repeats: true) { [weak self, weak view] _ in
                guard let self, let view, let page = view.url, page.scheme == "https", Guard.hosts.contains(page.host ?? "") else { return }
                view.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies in
                    guard self.timer != nil, let cookie = cookies.first(where: {
                        $0.name == "oauth_token" && Guard.hosts.contains($0.domain.trimmingCharacters(in: CharacterSet(charactersIn: ".")))
                    }) else { return }
                    if self.found(cookie.value) { self.stop() }
                }
            }
        }
        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            let url = action.request.url
            let known = url?.scheme == "https" && Guard.hosts.contains(url?.host ?? "")
            decisionHandler(known || action.targetFrame?.isMainFrame == false ? .allow : .cancel)
        }
    }
}

struct WebPlayer: UIViewRepresentable {
    let url: URL
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.allowsPictureInPictureMediaPlayback = false
        let view = WKWebView(frame: .zero, configuration: config)
        guard let bundle = Bundle.main.bundleIdentifier else { return view }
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
