import SwiftUI
import os
import SQLite3
import CoreLocation
import AVFoundation
import Photos
import Contacts
import UserNotifications

// Every action writes one "FIXTURE: ..." line to the unified log (NSLog) so tests can assert on it.
let fixtureLogger = Logger(subsystem: "adbugger.fixture", category: "e2e")
func flog(_ message: String) {
    NSLog("FIXTURE: %@", message)
    fixtureLogger.notice("FIXTURE: \(message, privacy: .public)")
}

let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]

func seedData() {
    UserDefaults.standard.set("fixture_value", forKey: "fixture_key")
    try? "fixture-file-content".write(to: documents.appendingPathComponent("fixture.txt"), atomically: true, encoding: .utf8)
    var db: OpaquePointer?
    let path = documents.appendingPathComponent("fixture.db").path
    if sqlite3_open(path, &db) == SQLITE_OK {
        sqlite3_exec(db, "CREATE TABLE IF NOT EXISTS items (id INTEGER PRIMARY KEY, name TEXT);" +
            "INSERT OR REPLACE INTO items (id, name) VALUES (1, 'fixture-row');", nil, nil, nil)
        sqlite3_close(db)
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        seedData()
        flog("launched args=\(CommandLine.arguments.dropFirst().joined(separator: ","))")
        return true
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        let data = try? JSONSerialization.data(withJSONObject: notification.request.content.userInfo, options: [.sortedKeys])
        flog("push payload=\(String(data: data ?? Data(), encoding: .utf8) ?? "")")
        return [.banner]
    }
}

final class LocationModel: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var text = "location: none"
    private let manager = CLLocationManager()

    override init() {
        super.init()
        manager.delegate = self
    }

    func start() {
        manager.requestWhenInUseAuthorization()
        manager.startUpdatingLocation()
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let l = locations.last else { return }
        text = String(format: "location: %.4f,%.4f", l.coordinate.latitude, l.coordinate.longitude)
        flog(text)
    }
}

@main
struct FixtureApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate
    @StateObject private var location = LocationModel()
    @State private var field = ""
    @FocusState private var focused: Bool
    @State private var lastUrl = "url: none"
    @State private var status = "status: idle"
    @State private var busy = false

    var body: some Scene {
        WindowGroup {
            ScrollView {
                VStack(spacing: 10) {
                    Text("ADBugger Fixture").font(.title2).accessibilityIdentifier("fixture.title")
                    TextField("Type here", text: $field)
                        .textFieldStyle(.roundedBorder)
                        .accessibilityIdentifier("fixture.textfield")
                        .focused($focused)
                        .submitLabel(.done)
                        .onSubmit { focused = false; flog("submitted") }
                        .onChange(of: field) { _, v in flog("text=\(v)") }
                    Text(lastUrl).accessibilityIdentifier("fixture.url")
                    Text(status).accessibilityIdentifier("fixture.status")
                    Text(location.text).accessibilityIdentifier("fixture.location")
                    action("Log action", "fixture.log") { flog("button log pressed"); status = "status: logged" }
                    action("Camera", "fixture.camera") {
                        AVCaptureDevice.requestAccess(for: .video) { flog("camera granted=\($0)") }
                    }
                    action("Photos", "fixture.photos") {
                        PHPhotoLibrary.requestAuthorization(for: .readWrite) { flog("photos status=\($0.rawValue)") }
                    }
                    action("Location", "fixture.locationbtn") { location.start() }
                    action("Contacts", "fixture.contacts") {
                        CNContactStore().requestAccess(for: .contacts) { g, _ in flog("contacts granted=\(g)") }
                    }
                    action("Notifications", "fixture.notifications") {
                        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { g, _ in flog("notifications granted=\(g)") }
                    }
                    action(busy ? "Stop busy loop" : "Busy loop", "fixture.busy") { toggleBusy() }
                    action("Crash", "fixture.crash") { flog("crashing"); fatalError("Fixture crash button") }
                    Color.clear.frame(height: 400)
                }
                .padding()
            }
            .onOpenURL { url in
                lastUrl = "url: \(url.absoluteString)"
                flog("url=\(url.absoluteString)")
            }
        }
    }

    private func action(_ title: String, _ id: String, _ run: @escaping () -> Void) -> some View {
        Button(title, action: run).buttonStyle(.borderedProminent).accessibilityIdentifier(id)
    }

    private func toggleBusy() {
        busy.toggle()
        flog("busy=\(busy)")
        busyFlag.value = busy
        guard busy else { return }
        let queue = DispatchQueue.global(qos: .userInitiated)
        for _ in 0..<2 {
            queue.async {
                var x = 0.0
                while busyFlag.value { x += sin(x) + 1 }
                sink.value = x
            }
        }
    }
}

final class BusyFlag { var value = false }
final class Sink { var value = 0.0 }
let sink = Sink()
let busyFlag = BusyFlag()
