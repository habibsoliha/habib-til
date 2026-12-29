import ARKit
import simd
import UIKit

final class Maslahat: UILabel {
    override func drawText(in r: CGRect) { super.drawText(in: r.insetBy(dx: 12, dy: 6)) }
    override var intrinsicContentSize: CGSize { let s = super.intrinsicContentSize; return CGSize(width: s.width + 24, height: s.height + 20) }
}

/// LiDAR'siz iPhone: ekran markazidagi nishon bilan burchaklar belgilanadi (Android'dagi bilan bir xil ishlaydi)
final class NuqtaSkaneri: UIViewController, ARSessionDelegate {
    private let tugadi: (Result<[String: Any], SkanerXato>) -> Void
    private let ar = ARSCNView()
    private let chizma = ChizmaView()
    private let maslahat = Maslahat()
    private let qosh = Uslub.tugma("+ Burchak", Uslub.oltin, .black)
    private let orqaga = Uslub.tugma("↶", .white, Uslub.yashil)
    private let tayyor = Uslub.tugma("Tayyor", UIColor(red: 0.06, green: 0.42, blue: 0.28, alpha: 1), .white)
    private var nuqta: [ARAnchor] = []
    private var pol: ARPlaneAnchor?
    private var nishon: simd_float3?
    private var yopiladi = false, tugagan = false

    init(_ t: @escaping (Result<[String: Any], SkanerXato>) -> Void) { tugadi = t; super.init(nibName: nil, bundle: nil) }
    required init?(coder: NSCoder) { fatalError("init(coder:) ishlatilmaydi") }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }
    override var prefersStatusBarHidden: Bool { true }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        ar.session.delegate = self
        chizma.backgroundColor = .clear; chizma.isUserInteractionEnabled = false
        for v in [ar, chizma] as [UIView] {
            v.frame = view.bounds; v.autoresizingMask = [.flexibleWidth, .flexibleHeight]; view.addSubview(v)
        }
        maslahat.backgroundColor = Uslub.yashil.withAlphaComponent(0.8); maslahat.textColor = .white
        maslahat.font = .systemFont(ofSize: 16); maslahat.numberOfLines = 0; maslahat.textAlignment = .center
        maslahat.layer.cornerRadius = 16; maslahat.clipsToBounds = true
        maslahat.translatesAutoresizingMaskIntoConstraints = false
        let x = Uslub.tugma("✕", .white, Uslub.yashil)
        x.accessibilityLabel = "Yopish"; orqaga.accessibilityLabel = "Oxirgi burchakni o'chirish"
        x.addTarget(self, action: #selector(bekor), for: .touchUpInside)
        qosh.addTarget(self, action: #selector(qoshildi), for: .touchUpInside)
        orqaga.addTarget(self, action: #selector(qaytdi), for: .touchUpInside)
        tayyor.addTarget(self, action: #selector(yakun), for: .touchUpInside)
        let past = UIStackView(arrangedSubviews: [orqaga, qosh, tayyor])
        past.spacing = 10; past.translatesAutoresizingMaskIntoConstraints = false
        [maslahat, x, past].forEach(view.addSubview)
        let g = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            x.topAnchor.constraint(equalTo: g.topAnchor, constant: 12), x.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -14), x.widthAnchor.constraint(equalToConstant: 52),
            maslahat.topAnchor.constraint(equalTo: g.topAnchor, constant: 12), maslahat.leadingAnchor.constraint(equalTo: g.leadingAnchor, constant: 14), maslahat.trailingAnchor.constraint(equalTo: x.leadingAnchor, constant: -10),
            past.leadingAnchor.constraint(equalTo: g.leadingAnchor, constant: 14), past.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -14), past.bottomAnchor.constraint(equalTo: g.bottomAnchor, constant: -14),
            orqaga.widthAnchor.constraint(equalToConstant: 60), qosh.widthAnchor.constraint(equalTo: tayyor.widthAnchor, multiplier: 1.4)
        ])
        holat("Telefonni sekin yurgizib, polni ko'rsating")
    }

    override func viewWillAppear(_ a: Bool) {
        super.viewWillAppear(a)
        UIApplication.shared.isIdleTimerDisabled = true
        let c = ARWorldTrackingConfiguration(); c.planeDetection = [.horizontal]
        ar.session.run(c)
    }

    override func viewWillDisappear(_ a: Bool) {
        super.viewWillDisappear(a)
        UIApplication.shared.isIdleTimerDisabled = false
        ar.session.pause()
    }

    // ARSessionDelegate — asosiy oqimda chaqiriladi
    func session(_ s: ARSession, didUpdate f: ARFrame) {
        nishon = nil; yopiladi = false
        guard case .normal = f.camera.trackingState else {
            chizma.yangila([], nil, false) { _ in nil }
            holat(sabab(f.camera.trackingState)); return
        }
        let kamY = f.camera.transform.columns.3.y
        if nuqta.isEmpty {
            // eng past gorizontal tekislik = pol; stol usti olinmasin
            pol = f.anchors.compactMap { $0 as? ARPlaneAnchor }
                .filter { $0.alignment == .horizontal && kamY - $0.transform.columns.3.y > 0.6 }
                .min { $0.transform.columns.3.y < $1.transform.columns.3.y }
        }
        let n = burchaklar(f)
        if let p = pol { nishon = polgaNur(n.first?.y ?? p.transform.columns.3.y) }
        if let t = nishon, n.count >= 3, masofa(n[0], t) < 0.25 { nishon = n[0]; yopiladi = true }
        chizma.yangila(n, nishon, yopiladi) { [ar] p in
            let s = ar.projectPoint(SCNVector3(p.x, p.y, p.z))
            let ichki = f.camera.transform.inverse * simd_float4(p.x, p.y, p.z, 1)
            return ichki.z < -0.05 ? CGPoint(x: CGFloat(s.x), y: CGFloat(s.y)) : nil
        }
        holat(pol == nil ? "Telefonni sekin yurgizib, polni ko'rsating"
            : nishon == nil ? "Nishonni pol va devor tutashgan joyga qarating"
            : yopiladi ? "Xona yopildi. «Yopish»ni bosing"
            : n.isEmpty ? "Nishonni xona burchagiga qarating va «+ Burchak»ni bosing"
            : n.count < 3 ? "Keyingi burchakka o'ting: devor bo'ylab ketma-ket"
            : "Davom eting yoki birinchi burchakka qaytib yoping")
    }

    func session(_ s: ARSession, didFailWithError e: Error) { tugat(.failure(SkanerXato(matn: "Kamera ishlamadi", kod: "XATO"))) }

    private func sabab(_ h: ARCamera.TrackingState) -> String {
        if case .limited(let r) = h {
            switch r {
            case .excessiveMotion: return "Telefonni sekinroq yurgizing"
            case .insufficientFeatures: return "Yorug'roq yoki buyumli joyga qarating"
            default: break
            }
        }
        return "Telefonni sekin yurgizib, polni ko'rsating"
    }

    /// ARKit langar o'rnini aniqlashtirib boradi — kadrdagi yangi holati olinadi
    private func burchaklar(_ f: ARFrame) -> [simd_float3] {
        nuqta.map { a in
            let t = (f.anchors.first { $0.identifier == a.identifier } ?? a).transform.columns.3
            return simd_float3(t.x, t.y, t.z)
        }
    }

    private func masofa(_ a: simd_float3, _ b: simd_float3) -> Float { hypotf(a.x - b.x, a.z - b.z) }

    private func polgaNur(_ y: Float) -> simd_float3? {
        let m = CGPoint(x: ar.bounds.midX, y: ar.bounds.midY)
        let a = ar.unprojectPoint(SCNVector3(Float(m.x), Float(m.y), 0)), b = ar.unprojectPoint(SCNVector3(Float(m.x), Float(m.y), 1))
        let d = simd_float3(b.x - a.x, b.y - a.y, b.z - a.z)
        guard d.y < -1e-4 else { return nil }
        let k = (y - a.y) / d.y
        guard k > 0, hypotf(k * d.x, k * d.z) < 12 else { return nil }
        return simd_float3(a.x + k * d.x, y, a.z + k * d.z)
    }

    private func holat(_ m: String) {
        if maslahat.text != m { maslahat.text = m }
        let q = yopiladi ? "Yopish" : "+ Burchak"
        if qosh.title(for: .normal) != q { UIView.performWithoutAnimation { qosh.setTitle(q, for: .normal); qosh.layoutIfNeeded() } }
        for (b, y) in [(qosh, nishon != nil), (orqaga, !nuqta.isEmpty), (tayyor, nuqta.count >= 3)] where b.isEnabled != y || b.alpha == 1 && !y {
            b.isEnabled = y; b.alpha = y ? 1 : 0.45
        }
    }

    @objc private func qoshildi() {
        if yopiladi { yakun(); return }
        guard let t = nishon, let f = ar.session.currentFrame else { return }
        if let o = burchaklar(f).last, masofa(o, t) < 0.05 { return }
        var m = matrix_identity_float4x4; m.columns.3 = simd_float4(t.x, t.y, t.z, 1)
        let a = ARAnchor(name: "burchak", transform: m)
        ar.session.add(anchor: a); nuqta.append(a)
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
    }

    @objc private func qaytdi() { if let a = nuqta.popLast() { ar.session.remove(anchor: a) } }
    @objc private func bekor() { tugat(.failure(.bekor)) }

    @objc private func yakun() {
        guard nuqta.count >= 3, let f = ar.session.currentFrame else { return }
        tugat(.success(["birlik": "m", "burchak": burchaklar(f).map { [Double($0.x), Double($0.z)] }]))
    }

    private func tugat(_ r: Result<[String: Any], SkanerXato>) {
        if tugagan { return }; tugagan = true
        dismiss(animated: true) { self.tugadi(r) }
    }
}

final class ChizmaView: UIView {
    private var n: [simd_float3] = [], nishon: simd_float3?, yop = false
    private var ekran: (simd_float3) -> CGPoint? = { _ in nil }

    func yangila(_ n: [simd_float3], _ t: simd_float3?, _ y: Bool, _ e: @escaping (simd_float3) -> CGPoint?) {
        self.n = n; nishon = t; yop = y; ekran = e; setNeedsDisplay()
    }

    private func devor(_ c: CGContext, _ a: simd_float3, _ b: simd_float3, _ rang: UIColor) {
        // kamera orqasidagi uchi ko'rinmasa, ko'rinadigan qismigacha qisqartiriladi
        var p = ekran(a), q = ekran(b)
        if p == nil && q == nil { return }
        if p == nil || q == nil {
            for k in stride(from: Float(0.05), through: 0.95, by: 0.05) {
                let m = p == nil ? a + (b - a) * k : b + (a - b) * k
                if let s = ekran(m) { if p == nil { p = s } else { q = s }; break }
            }
        }
        guard let u = p, let v = q else { return }
        c.setStrokeColor(rang.cgColor); c.setLineWidth(4); c.setLineCap(.round)
        c.move(to: u); c.addLine(to: v); c.strokePath()
        let m = hypotf(a.x - b.x, a.z - b.z); if m < 0.05 { return }
        let t = NSAttributedString(string: String(format: "%.2f m", m), attributes: [.font: UIFont.boldSystemFont(ofSize: 16), .foregroundColor: UIColor.white])
        let s = t.size(), r = CGRect(x: (u.x + v.x) / 2 - s.width / 2, y: (u.y + v.y) / 2 - s.height / 2, width: s.width, height: s.height)
        Uslub.yashil.withAlphaComponent(0.87).setFill()
        UIBezierPath(roundedRect: r.insetBy(dx: -9, dy: -4), cornerRadius: 12).fill()
        t.draw(in: r)
    }

    override func draw(_ rect: CGRect) {
        guard let c = UIGraphicsGetCurrentContext() else { return }
        for i in n.indices.dropFirst() { devor(c, n[i - 1], n[i], Uslub.oltin) }
        if let t = nishon, let o = n.last { devor(c, o, t, yop ? Uslub.oltin : UIColor.white.withAlphaComponent(0.8)) }
        for (i, p) in n.enumerated() {
            guard let s = ekran(p) else { continue }
            UIColor.white.setFill(); UIBezierPath(arcCenter: s, radius: 9, startAngle: 0, endAngle: .pi * 2, clockwise: true).fill()
            (i == 0 ? UIColor.systemRed : Uslub.yashil).setFill(); UIBezierPath(arcCenter: s, radius: 6, startAngle: 0, endAngle: .pi * 2, clockwise: true).fill()
        }
        let m = CGPoint(x: bounds.midX, y: bounds.midY), rang = nishon == nil ? UIColor.white.withAlphaComponent(0.6) : Uslub.oltin
        rang.set()
        let h = UIBezierPath(arcCenter: m, radius: 16, startAngle: 0, endAngle: .pi * 2, clockwise: true); h.lineWidth = 4; h.stroke()
        UIBezierPath(arcCenter: m, radius: 3, startAngle: 0, endAngle: .pi * 2, clockwise: true).fill()
    }
}
