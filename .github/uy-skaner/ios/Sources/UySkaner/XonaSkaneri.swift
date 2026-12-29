#if canImport(RoomPlan) && !targetEnvironment(simulator)
import RoomPlan
import simd
import UIKit

/// LiDAR'li iPhone Pro / iPad Pro: Apple RoomPlan xonani o'zi taniydi (devor, eshik, deraza, jihoz)
@available(iOS 16.0, *)
@objc(UySkanerXonaSkaneri)
final class XonaSkaneri: UIViewController, RoomCaptureViewDelegate {
    private let tugadi: (Result<[String: Any], SkanerXato>) -> Void
    private var kamera: RoomCaptureView!
    private let tayyor = Uslub.tugma("Tayyor", Uslub.oltin, .black)
    private var tugagan = false

    init(_ t: @escaping (Result<[String: Any], SkanerXato>) -> Void) { tugadi = t; super.init(nibName: nil, bundle: nil) }
    required init?(coder: NSCoder) { fatalError("init(coder:) ishlatilmaydi") }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }

    override func viewDidLoad() {
        super.viewDidLoad()
        kamera = RoomCaptureView(frame: view.bounds)
        kamera.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        kamera.delegate = self
        view.addSubview(kamera)
        let x = Uslub.tugma("✕", .white, Uslub.yashil); x.accessibilityLabel = "Yopish"
        x.addTarget(self, action: #selector(bekor), for: .touchUpInside)
        tayyor.addTarget(self, action: #selector(toxtat), for: .touchUpInside)
        view.addSubview(x); view.addSubview(tayyor)
        let g = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            x.topAnchor.constraint(equalTo: g.topAnchor, constant: 12), x.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -14), x.widthAnchor.constraint(equalToConstant: 52),
            tayyor.topAnchor.constraint(equalTo: g.topAnchor, constant: 12), tayyor.leadingAnchor.constraint(equalTo: g.leadingAnchor, constant: 14), tayyor.widthAnchor.constraint(equalToConstant: 120)
        ])
    }

    override func viewDidAppear(_ a: Bool) {
        super.viewDidAppear(a)
        UIApplication.shared.isIdleTimerDisabled = true
        kamera.captureSession.run(configuration: RoomCaptureSession.Configuration())
    }

    override func viewWillDisappear(_ a: Bool) {
        super.viewWillDisappear(a)
        UIApplication.shared.isIdleTimerDisabled = false
    }

    @objc private func toxtat() { tayyor.isEnabled = false; tayyor.setTitle("…", for: .normal); kamera.captureSession.stop() }
    @objc private func bekor() { let t = tugagan; tugat(.failure(.bekor)); if !t { kamera.captureSession.stop() } }

    func captureView(shouldPresent d: CapturedRoomData, error: Error?) -> Bool { !tugagan }

    func captureView(didPresent r: CapturedRoom, error: Error?) {
        if let e = error, r.walls.isEmpty { tugat(.failure(SkanerXato(matn: e.localizedDescription, kod: "XATO"))); return }
        func kesma(_ s: CapturedRoom.Surface) -> [Double] {
            let c = s.transform.columns.3, u = s.transform.columns.0 * (s.dimensions.x / 2)
            return [Double(c.x - u.x), Double(c.z - u.z), Double(c.x + u.x), Double(c.z + u.z)]
        }
        var burchak: [[Double]] = []
        if #available(iOS 17.0, *), let p = r.floors.first, p.polygonCorners.count >= 3 {
            burchak = p.polygonCorners.map { q in
                let w = p.transform * simd_float4(q.x, q.y, q.z, 1)
                return [Double(w.x), Double(w.z)]
            }
        }
        let jihoz: [[String: Any]] = r.objects.map {
            ["tur": String(describing: $0.category), "x": Double($0.transform.columns.3.x), "z": Double($0.transform.columns.3.z)]
        }
        tugat(.success(["birlik": "m", "burchak": burchak, "devor": r.walls.map(kesma), "eshik": (r.doors + r.openings).map(kesma), "deraza": r.windows.map(kesma), "jihoz": jihoz]))
    }

    private func tugat(_ r: Result<[String: Any], SkanerXato>) {
        DispatchQueue.main.async {
            if self.tugagan { return }; self.tugagan = true
            self.dismiss(animated: true) { self.tugadi(r) }
        }
    }
}
#endif
