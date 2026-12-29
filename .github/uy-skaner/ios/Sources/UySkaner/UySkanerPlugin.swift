import ARKit
import AVFoundation
import Capacitor
import UIKit
#if canImport(RoomPlan) && !targetEnvironment(simulator)
import RoomPlan
#endif

/// mavjud() -> { turi: "skaner" (LiDAR) | "nuqta" (ARKit, burchaklar qo'lda) | "yoq" }
/// olch()   -> { burchak, devor, eshik, deraza, jihoz } metrda, yuqoridan ko'rinish [x, z]
@objc(UySkanerPlugin)
public class UySkanerPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "UySkanerPlugin"
    public let jsName = "UySkaner"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "mavjud", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "olch", returnType: CAPPluginReturnPromise)
    ]

    private var turi: String {
        #if canImport(RoomPlan) && !targetEnvironment(simulator)
        if #available(iOS 16.0, *), RoomCaptureSession.isSupported { return "skaner" }
        #endif
        return ARWorldTrackingConfiguration.isSupported ? "nuqta" : "yoq"
    }

    @objc func mavjud(_ call: CAPPluginCall) {
        DispatchQueue.main.async { call.resolve(["turi": self.turi]) }
    }

    @objc func olch(_ call: CAPPluginCall) {
        AVCaptureDevice.requestAccess(for: .video) { ruxsat in
            DispatchQueue.main.async {
                guard ruxsat else { call.reject("Kameraga ruxsat berilmadi", "RUXSAT"); return }
                self.och(call)
            }
        }
    }

    private func och(_ call: CAPPluginCall) {
        let tugadi: (Result<[String: Any], SkanerXato>) -> Void = { r in
            switch r {
            case .success(let d): call.resolve(d)
            case .failure(let e): call.reject(e.matn, e.kod)
            }
        }
        let vc: UIViewController
        switch turi {
        case "skaner":
            #if canImport(RoomPlan) && !targetEnvironment(simulator)
            if #available(iOS 16.0, *) { vc = XonaSkaneri(tugadi) } else { vc = NuqtaSkaneri(tugadi) }
            #else
            vc = NuqtaSkaneri(tugadi)
            #endif
        case "nuqta": vc = NuqtaSkaneri(tugadi)
        default: call.reject("Bu telefonda kamera bilan o'lchash ishlamaydi", "XATO"); return
        }
        vc.modalPresentationStyle = .fullScreen
        guard let asos = bridge?.viewController else { call.reject("Oyna topilmadi", "XATO"); return }
        asos.present(vc, animated: true)
    }
}

struct SkanerXato: Error {
    let matn: String, kod: String
    static let bekor = SkanerXato(matn: "Bekor qilindi", kod: "BEKOR")
}

enum Uslub {
    static let yashil = UIColor(red: 0, green: 0.227, blue: 0.141, alpha: 1)
    static let oltin = UIColor(red: 0.788, green: 0.635, blue: 0.153, alpha: 1)

    static func tugma(_ t: String, _ fon: UIColor, _ rang: UIColor) -> UIButton {
        let b = UIButton(type: .system)
        b.setTitle(t, for: .normal); b.setTitleColor(rang, for: .normal); b.backgroundColor = fon
        b.titleLabel?.font = .boldSystemFont(ofSize: 17); b.layer.cornerRadius = 26
        b.translatesAutoresizingMaskIntoConstraints = false
        b.heightAnchor.constraint(equalToConstant: 52).isActive = true
        return b
    }
}
