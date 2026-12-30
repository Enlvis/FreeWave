import XCTest

/// Pierwsze uruchomienie, granie, zamknięcie i kolejne otwarcia. Uruchamia to relaunch-ios.yml.
final class Relaunch: XCTestCase {
    let app = XCUIApplication()
    func say(_ text: String) { print("::notice::\(text)") }
    func shot(_ name: String) {
        try? FileManager.default.createDirectory(atPath: "/tmp/shots", withIntermediateDirectories: true)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/shots/\(name).png"))
    }
    func find(_ label: String) -> XCUIElement { app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch }
    @discardableResult func tap(_ labels: [String], _ wait: Double = 20) -> Bool {
        let end = Date().addingTimeInterval(wait)
        repeat {
            for label in labels {
                let item = find(label)
                if item.exists { item.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); return true }
            }
            Thread.sleep(forTimeInterval: 0.5)
        } while Date() < end
        say("Brak przycisku \(labels)")
        return false
    }
    func plays(_ name: String) {
        let ok = find("Pauza").waitForExistence(timeout: 40)
        say("\(ok ? "OK" : "BŁĄD"): \(name)")
        shot(name.replacingOccurrences(of: " ", with: "-"))
        if !ok { print(app.debugDescription.prefix(6000)) }
        XCTAssertTrue(ok, name)
    }
    func testAgainAndAgain() {
        continueAfterFailure = true
        app.launch()
        tap(["Zaczynamy", "Get started"], 60)
        tap(["Polski"])
        tap(["Rock"])
        tap(["Gotowe"])
        tap(["Odtwórz"], 60)
        plays("pierwsze granie")
        for i in 1...3 { tap(["Następny"]); Thread.sleep(forTimeInterval: 4); plays("kolejny utwór \(i)") }
        tap(["Pauza"]); Thread.sleep(forTimeInterval: 2); tap(["Odtwórz"]); plays("wznowienie")
        for i in 1...3 {
            if i % 2 == 1 { XCUIDevice.shared.press(.home); Thread.sleep(forTimeInterval: 5) }
            app.terminate()
            Thread.sleep(forTimeInterval: 3)
            app.launch()
            let open = find("Biblioteka").waitForExistence(timeout: 40)
            say("\(open ? "OK" : "BŁĄD"): otwarcie \(i + 1)")
            XCTAssertTrue(open)
            Thread.sleep(forTimeInterval: 4)
            tap(["Odtwórz"])
            plays("granie po otwarciu \(i + 1)")
            tap(["Następny"]); Thread.sleep(forTimeInterval: 4)
            plays("następny po otwarciu \(i + 1)")
        }
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 15)
        app.activate()
        plays("powrót z tła")
    }
    func sees(_ part: String, _ name: String) {
        let ok = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", part)).firstMatch.waitForExistence(timeout: 25)
        say("\(ok ? "OK" : "BŁĄD"): \(name)")
        shot(name.replacingOccurrences(of: " ", with: "-"))
        if !ok { print(app.debugDescription.prefix(6000)) }
        XCTAssertTrue(ok, name)
    }
    func drag(_ from: Double, _ to: Double) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: from))
        start.press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: to)))
        Thread.sleep(forTimeInterval: 2)
    }
    /// Korektor, wyłącznik czasowy i kopia zapasowa. Aplikacja ma już dane z poprzedniego testu albo zaczyna od nowa.
    func testExtras() {
        continueAfterFailure = true
        app.launch()
        if tap(["Zaczynamy", "Get started"], 10) { tap(["Polski"]); tap(["Rock"]); tap(["Gotowe"]) }
        tap(["Odtwórz"], 60)
        plays("granie przed włączeniem korektora")
        // Powiadomienie o nowej wersji zasłania przyciski u góry.
        tap(["Zamknij"], 12)
        tap(["Biblioteka"]); tap(["Ustawienia"])
        tap(["Korektor"]); Thread.sleep(forTimeInterval: 3)
        // Miniodtwarzacz zasłania gotowe ustawienia na małym ekranie. Ciągniemy za tytuł, żeby nie ruszyć suwaków.
        drag(0.2, 0.01)
        tap(["Więcej basu"]); Thread.sleep(forTimeInterval: 5)
        plays("granie z korektorem")
        tap(["Następny"]); Thread.sleep(forTimeInterval: 6)
        plays("następny z korektorem")
        tap(["Mniej basu"]); tap(["Płasko"]); Thread.sleep(forTimeInterval: 3)
        plays("zmiana ustawienia w trakcie")
        drag(0.1, 0.6)
        tap(["Wróć"])
        tap(["Wyłącznik czasowy"]); tap(["15 min"])
        sees("14:", "wyłącznik odlicza")
        tap(["15 min"]); tap(["Wróć"])
        tap(["Kopia zapasowa"]); tap(["Zapisz kopię"])
        Thread.sleep(forTimeInterval: 6)
        shot("okno zapisu")
        tap(["Save", "Move", "Zachowaj"], 120)
        if find("Replace").waitForExistence(timeout: 3) { tap(["Replace"]) }
        sees("Kopia zapisana", "kopia zapisana")
        tap(["Przywróć"])
        Thread.sleep(forTimeInterval: 6)
        shot("okno wyboru")
        tap(["Browse"], 30)
        tap(["On My iPhone"], 10)
        let file = app.cells.matching(NSPredicate(format: "label CONTAINS %@", "FreeWave-kopia")).firstMatch
        if file.waitForExistence(timeout: 90) { file.tap() } else { print(app.debugDescription.prefix(6000)) }
        sees("Przywrócono", "kopia przywrócona")
    }
}
