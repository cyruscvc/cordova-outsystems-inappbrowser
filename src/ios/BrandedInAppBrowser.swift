import UIKit
import WebKit
import Cordova

@objc(BrandedInAppBrowser)
final class BrandedInAppBrowser: CDVPlugin {
    private var config: [String: Any]?
    private weak var previous: UIViewController?
    private weak var browser: UIViewController?
    private var timer: Timer?
    private var header: Header?
    private var expires: Date = .distantPast

    @objc(arm:) func arm(_ command: CDVInvokedUrlCommand) {
        DispatchQueue.main.async {
            self.clear()
            guard let cfg = command.arguments.first as? [String: Any] else { self.reply(command, false); return }
            self.config = cfg
            self.previous = self.viewController.presentedViewController
            self.expires = Date().addingTimeInterval(15)
            self.reply(command, true)
        }
    }
    @objc(attach:) func attach(_ command: CDVInvokedUrlCommand) {
        DispatchQueue.main.async {
            guard self.config != nil, Date() < self.expires,
                  let vc = self.viewController.presentedViewController, vc !== self.previous,
                  NSStringFromClass(type(of: vc)).contains("OSIABWebViewController") else {
                self.clear(); self.reply(command, false); return
            }
            self.browser = vc
            self.timer = Timer(timeInterval: 0.2, repeats: true) { [weak self] _ in self?.refresh() }
            if let t = self.timer { RunLoop.main.add(t, forMode: .common) }
            self.refresh()
            self.reply(command, true)
        }
    }
    @objc(reset:) func reset(_ command: CDVInvokedUrlCommand) {
        DispatchQueue.main.async { self.clear(); self.reply(command, true) }
    }
    private func reply(_ command: CDVInvokedUrlCommand, _ ok: Bool) {
        commandDelegate.send(CDVPluginResult(status: ok ? CDVCommandStatus_OK : CDVCommandStatus_ERROR), callbackId: command.callbackId)
    }
    private func clear() {
        timer?.invalidate(); timer = nil; header?.removeFromSuperview(); header = nil; config = nil; browser = nil; previous = nil
    }
    private func findWeb(_ view: UIView) -> WKWebView? {
        if let w = view as? WKWebView { return w }
        for child in view.subviews { if let w = findWeb(child) { return w } }
        return nil
    }
    private func origin(_ url: URL?) -> String {
        guard let u = url, u.scheme?.lowercased() == "https", let h = u.host, u.user == nil, u.password == nil else { return "" }
        let port = u.port.flatMap { $0 == 443 ? nil : ":\($0)" } ?? ""
        return "https://" + h.lowercased() + port
    }
    private func refresh() {
        guard let vc = browser, vc.presentingViewController != nil, let cfg = config, let view = vc.viewIfLoaded else { clear(); return }
        // Do not cover the official toolbar on error pages, redirects or unknown layouts.
        guard let web = findWeb(view), web.window != nil, !web.isHidden,
              origin(web.url) == cfg["origin"] as? String else { header?.removeFromSuperview(); header = nil; return }
        let webFrame = web.convert(web.bounds, to: view)
        let safe = view.safeAreaLayoutGuide.layoutFrame
        let height = webFrame.minY - safe.minY
        guard height >= 44, height <= 100, safe.width > 100 else { header?.removeFromSuperview(); header = nil; return }
        if header == nil {
            let bar = Header(cfg)
            bar.exit.addTarget(self, action: #selector(closeBrowser), for: .touchUpInside)
            header = bar; view.addSubview(bar)
        }
        header?.frame = CGRect(x: safe.minX, y: safe.minY, width: safe.width, height: height)
        if let bar = header { view.bringSubviewToFront(bar) }
    }
    @objc private func closeBrowser() {
        guard let vc = browser, vc.presentedViewController == nil else { return }
        // The official OSIABWebViewController overrides dismiss and emits its normal close callback.
        clear(); vc.dismiss(animated: true)
    }
}

private final class Header: UIView {
    let exit = UIButton(type: .system)
    private let gradient = CAGradientLayer()
    init(_ cfg: [String: Any]) {
        super.init(frame: .zero)
        isOpaque = true
        let start = Self.color(cfg["start"] as? String, .systemBackground)
        let end = Self.color(cfg["end"] as? String, .systemBackground)
        let fg = Self.color(cfg["text"] as? String, .label)
        backgroundColor = start
        gradient.colors = [start.cgColor,end.cgColor]; gradient.startPoint = CGPoint(x:0,y:0.5); gradient.endPoint = CGPoint(x:1,y:0.5)
        layer.insertSublayer(gradient, at:0)
        let title = UILabel(); title.text = cfg["title"] as? String; title.font = .preferredFont(forTextStyle:.headline); title.textColor = fg; title.lineBreakMode = .byTruncatingTail
        let host = UILabel(); host.text = cfg["origin"] as? String; host.font = .systemFont(ofSize:11); host.textColor = fg; host.lineBreakMode = .byTruncatingTail
        let labels = UIStackView(arrangedSubviews:[title,host]); labels.axis = .vertical
        let row = UIStackView(); row.axis = .horizontal; row.alignment = .center; row.spacing = 10; row.translatesAutoresizingMaskIntoConstraints = false
        if let img = Self.image(cfg["icon"] as? String) {
            let icon = UIImageView(image:img); icon.contentMode = .scaleAspectFit; row.addArrangedSubview(icon)
            NSLayoutConstraint.activate([icon.widthAnchor.constraint(equalToConstant:32),icon.heightAnchor.constraint(equalToConstant:32)])
        }
        row.addArrangedSubview(labels)
        let appIconName = (((Bundle.main.infoDictionary?["CFBundleIcons"] as? [String:Any])?["CFBundlePrimaryIcon"] as? [String:Any])?["CFBundleIconFiles"] as? [String])?.last
        let fallback = appIconName.flatMap { UIImage(named:$0) }
        if let img = Self.image(cfg["closeIcon"] as? String) ?? fallback { exit.setImage(img.withRenderingMode(.alwaysOriginal), for:.normal); exit.imageView?.contentMode = .scaleAspectFit }
        else { exit.setTitle("Close",for:.normal); exit.tintColor = fg }
        exit.accessibilityLabel = "Return to host app"; exit.setContentCompressionResistancePriority(.required, for:.horizontal)
        row.addArrangedSubview(exit); addSubview(row)
        NSLayoutConstraint.activate([row.leadingAnchor.constraint(equalTo:leadingAnchor,constant:16),row.trailingAnchor.constraint(equalTo:trailingAnchor,constant:-12),row.centerYAnchor.constraint(equalTo:centerYAnchor),exit.widthAnchor.constraint(greaterThanOrEqualToConstant:44),exit.heightAnchor.constraint(equalToConstant:44)])
    }
    required init?(coder: NSCoder) { nil }
    override func layoutSubviews() { super.layoutSubviews(); gradient.frame = bounds }
    static func color(_ value:String?, _ fallback:UIColor) -> UIColor {
        guard let s=value,s.count==7,s.first=="#",let n=UInt32(s.dropFirst(),radix:16) else {return fallback}
        return UIColor(red:CGFloat((n>>16)&255)/255,green:CGFloat((n>>8)&255)/255,blue:CGFloat(n&255)/255,alpha:1)
    }
    static func image(_ value:String?) -> UIImage? {
        guard let s=value,s.count<=131072,let data=Data(base64Encoded:s),let image=UIImage(data:data),image.size.width*image.scale<=1024,image.size.height*image.scale<=1024 else {return nil}
        return image
    }
}
