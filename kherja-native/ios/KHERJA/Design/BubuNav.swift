import SwiftUI
import UIKit

// BUBU glass navigation — iOS twin of android ui/glass/BubuNav.kt. NOT VERIFIED (needs macOS).

// MARK: - Tab-bar visibility (pushed screens hide the floating bar)

/// Counts pushed screens that want the floating bottom bar hidden. Order-independent (push/pop safe).
final class BubuChrome: ObservableObject {
    @Published private(set) var hiders = 0
    var barHidden: Bool { hiders > 0 }
    func hide() { hiders += 1 }
    func show() { hiders = max(0, hiders - 1) }
}

private struct BubuChromeKey: EnvironmentKey {
    static let defaultValue: BubuChrome? = nil
}

extension EnvironmentValues {
    var bubuChrome: BubuChrome? {
        get { self[BubuChromeKey.self] }
        set { self[BubuChromeKey.self] = newValue }
    }
}

struct BubuChromeHider: ViewModifier {
    @Environment(\.bubuChrome) private var chrome
    let active: Bool
    @State private var registered = false

    func body(content: Content) -> some View {
        content
            .onAppear {
                if active && !registered {
                    registered = true
                    chrome?.hide()
                }
            }
            .onDisappear {
                if registered {
                    registered = false
                    chrome?.show()
                }
            }
    }
}

// MARK: - Bottom bar

struct BubuNavItem: Identifiable {
    let key: String
    let label: String
    let icon: String
    var badge: Int = 0
    var id: String { key }
}

/// Floating glass tab bar: full pill, thin material under a white tint, white hairline, 22 pt glyph + label-sm.
/// Selected = navy + FILLED symbol + a navy indicator that slides between tabs (matchedGeometryEffect).
/// Layout: a full-width container centres the pill; horizontal padding = page margin (never edge-glued, never
/// shifted by the companion overlay). Reduce Motion: the indicator jumps, no slide.
struct BubuBottomBar: View {
    let items: [BubuNavItem]
    let selectedKey: String
    let onSelect: (String) -> Void
    @State private var risen = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: 0) {
            ForEach(items) { item in
                let selected = item.key == selectedKey
                // Board .navb: active violet, idle #9A93B3.
                let tint = selected ? BubuColor.navy : BubuArtColor.hubMid
                Button(action: {
                    guard item.key != selectedKey else { return }
                    BubuHaptics.tap()
                    onSelect(item.key)
                }) {
                    VStack(spacing: 2) {
                        ZStack(alignment: .topTrailing) {
                            Group {
                                if let asset = Bubu3D.name(for: item.icon) {
                                    Bubu3DImage(asset: asset, size: 30).opacity(selected ? 1 : 0.62)
                                } else {
                                    BubuIcon(item.icon, size: 22, tint: tint, filled: selected)
                                }
                            }
                            .scaleEffect(selected && !reduceMotion ? 1.06 : 1)
                            if item.badge > 0 {
                                BubuBadge(count: item.badge).offset(x: 10, y: -6)
                            }
                        }
                        Text(item.label)
                            .bubuText(.labelSm, color: tint)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                    }
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(item.label)
                .accessibilityAddTraits(selected ? [.isSelected] : [])
            }
        }
        .padding(.horizontal, 16)
        .frame(height: 64)
        .background(Capsule().fill(LinearGradient(colors: [Color.white.opacity(0.82), Color.white.opacity(0.5)],
                                                  startPoint: .topLeading, endPoint: .bottomTrailing)))
        .background(Capsule().fill(.ultraThinMaterial))
        .overlay(Capsule().strokeBorder(Color.white.opacity(0.9), lineWidth: 1))
        .overlay(Capsule().strokeBorder(LinearGradient(colors: [Color.white, Color.white.opacity(0)],
                                                       startPoint: .top, endPoint: .center), lineWidth: 1.5))
        .shadow(color: BubuColor.shadowNavy.opacity(0.16), radius: 15, x: 0, y: 12)
        // Board: the pill springs up from below on first appearance (.7 s after .2 s).
        .offset(y: risen || reduceMotion ? 0 : 120)
        .opacity(risen || reduceMotion ? 1 : 0)
        .onAppear {
            guard !risen, !reduceMotion else { return }
            withAnimation(.spring(response: 0.55, dampingFraction: 0.72).delay(0.2)) { risen = true }
        }
        .frame(maxWidth: 520)
        .frame(maxWidth: .infinity, alignment: .center)
        .padding(.horizontal, BubuSpace.screen)
        .padding(.vertical, 12)
        .animation(reduceMotion ? nil : BubuMotionKit.surfaceIn, value: selectedKey)
    }
}

struct BubuTabPage: Identifiable {
    let item: BubuNavItem
    let content: AnyView
    var id: String { item.key }
}

/// Custom tab shell: all pages stay alive (state preserved); the glass bar floats at the bottom and hides
/// while a pushed screen is on top.
struct BubuTabShell: View {
    let pages: [BubuTabPage]
    @Binding var selected: String
    @StateObject private var chrome = BubuChrome()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            ForEach(pages) { page in
                page.content
                    .opacity(page.item.key == selected ? 1 : 0)
                    .allowsHitTesting(page.item.key == selected)
                    .accessibilityHidden(page.item.key != selected)
            }
        }
        .environment(\.bubuChrome, chrome)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if !chrome.barHidden {
                BubuBottomBar(items: pages.map { $0.item }, selectedKey: selected, onSelect: { selected = $0 })
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(reduceMotion ? nil : (chrome.barHidden ? BubuMotionKit.surfaceOut : BubuMotionKit.surfaceIn),
                   value: chrome.barHidden)
    }
}

// MARK: - Top bar & screen frame

/// Reference top bar: glass back circle · bold navy title · optional trailing glass circle.
struct BubuTopBar: View {
    let title: String
    var subtitle: String? = nil
    var onBack: (() -> Void)? = nil
    var trailingIcon: String? = nil
    var trailingLabel: String? = nil
    var trailingBadge: Int = 0
    var onTrailing: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 12) {
            if let onBack = onBack {
                GlassIconButton("chevron_left", accessibilityText: L("common.back"), mirror: true, action: onBack)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).bubuText(.heading).lineLimit(1)
                if let subtitle = subtitle {
                    Text(subtitle).bubuText(.bodySm).lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            if let trailingIcon = trailingIcon, let onTrailing = onTrailing {
                GlassIconButton(trailingIcon, badge: trailingBadge, accessibilityText: trailingLabel, action: onTrailing)
            }
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.vertical, 8)
    }
}

/// Standard screen frame: glass page background + top bar + (optionally scrolling) content.
/// Hides the system navigation bar (the glass top bar replaces it) and the floating tab bar when `showsBack`.
struct BubuScreen<Content: View>: View {
    var title: String?
    var subtitle: String?
    var showsBack: Bool
    var trailingIcon: String?
    var trailingLabel: String?
    var trailingBadge: Int
    var onTrailing: (() -> Void)?
    var scrolls: Bool
    private let content: Content
    @Environment(\.dismiss) private var dismiss

    init(title: String? = nil, subtitle: String? = nil, showsBack: Bool = true,
         trailingIcon: String? = nil, trailingLabel: String? = nil, trailingBadge: Int = 0,
         onTrailing: (() -> Void)? = nil, scrolls: Bool = true, @ViewBuilder content: () -> Content) {
        self.title = title
        self.subtitle = subtitle
        self.showsBack = showsBack
        self.trailingIcon = trailingIcon
        self.trailingLabel = trailingLabel
        self.trailingBadge = trailingBadge
        self.onTrailing = onTrailing
        self.scrolls = scrolls
        self.content = content()
    }

    var body: some View {
        BubuBackground {
            VStack(spacing: 0) {
                if title != nil || showsBack {
                    BubuTopBar(title: title ?? "", subtitle: subtitle,
                               onBack: showsBack ? { dismiss() } : nil,
                               trailingIcon: trailingIcon, trailingLabel: trailingLabel,
                               trailingBadge: trailingBadge, onTrailing: onTrailing)
                    .bubuHeaderIn()
                }
                if scrolls {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) { content }
                            .padding(.horizontal, BubuSpace.screen)
                            .padding(.top, 8)
                            .padding(.bottom, 24)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .bubuPageIn()
                    }
                    .scrollDismissesKeyboard(.interactively)
                } else {
                    content
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .modifier(BubuChromeHider(active: showsBack))
    }
}

extension View {
    /// Pins a call-to-action footer above the safe area / floating bar.
    func bubuFooter<F: View>(@ViewBuilder _ footer: () -> F) -> some View {
        let built = footer()
        return self.safeAreaInset(edge: .bottom, spacing: 0) {
            built
                .padding(.horizontal, BubuSpace.screen)
                .padding(.top, 10)
                .padding(.bottom, 12)
                .frame(maxWidth: .infinity)
                .background(BubuColor.backgroundBottom.opacity(0.94).ignoresSafeArea(edges: .bottom))
                .bubuFooterIn()
        }
    }
}

/// Stitch home header: px16 pt24 pb16; greeting body-sm secondary, name headline (navy), 44 pt bell with burgundy dot + 44 pt avatar.
struct BubuGreetingHeader: View {
    let greeting: String
    let name: String
    var notifications: Int = 0
    var onBell: () -> Void = {}
    var onAvatar: () -> Void = {}

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(greeting).bubuText(.bodySm, color: BubuColor.textSecondary)
                Text(name).bubuText(.heading).lineLimit(1)
            }
            Spacer(minLength: 8)
            GlassIconButton("notifications", size: 44, dot: notifications > 0,
                            accessibilityText: L("notifications.title"), action: onBell)
            Button(action: onAvatar) {
                BubuAvatar(name: name, size: 44)
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel(L("profile.title"))
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 24)
        .padding(.bottom, 16)
    }
}

// MARK: - Tabs

/// Segmented glass tabs with a blue pill.
struct BubuSegmentedTabs: View {
    let tabs: [String]
    @Binding var selected: Int
    @Namespace private var pill
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(tabs.enumerated()), id: \.offset) { index, label in
                let isSelected = index == selected
                Button(action: {
                    guard index != selected else { return }
                    BubuHaptics.tap()
                    if reduceMotion { selected = index } else { withAnimation(BubuMotionKit.surfaceIn) { selected = index } }
                }) {
                    Text(label)
                        .bubuText(.label, color: isSelected ? .white : BubuColor.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background {
                            if isSelected {
                                // Violet board: the active segment is a violet glass pill.
                                Color.clear.bubuVioletGlass(Capsule(), glow: false)
                                    .matchedGeometryEffect(id: "segment-pill", in: pill)
                            }
                        }
                        .contentShape(Capsule())
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
        }
        .padding(4)
        .glassSurface(Capsule())
    }
}

// MARK: - Route progress & timeline

/// Reference "Arriving in 3 min" stepper: burgundy origin dot → blue vehicle puck → destination dot.
struct BubuRouteProgress: View {
    let progress: Double
    var icon: String = "car"

    var body: some View {
        let p = CGFloat(min(1, max(0, progress)))
        GeometryReader { geo in
            let w = geo.size.width
            let puck: CGFloat = 36
            ZStack(alignment: .leading) {
                Capsule().fill(BubuColor.navy.opacity(0.18)).frame(height: 4)
                Capsule().fill(BubuColor.navy).frame(width: max(0, w * p), height: 4)
                Circle().fill(BubuColor.burgundy).frame(width: 16, height: 16)
                    .overlay(Circle().strokeBorder(Color.white, lineWidth: 3))
                HStack {
                    Spacer()
                    Circle().fill(BubuColor.navy.opacity(0.55)).frame(width: 16, height: 16)
                        .overlay(Circle().strokeBorder(Color.white, lineWidth: 3))
                }
                ZStack {
                    Circle().fill(BubuColor.navy)
                    Circle().strokeBorder(Color.white, lineWidth: 2)
                    BubuIcon(icon, size: 20, tint: .white)
                }
                .frame(width: puck, height: puck)
                .shadow(color: BubuColor.navy.opacity(0.35), radius: 6, x: 0, y: 4)
                .padding(.leading, (w - puck) * p)
            }
            .frame(maxHeight: .infinity)
        }
        .frame(height: 36)
        .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.6) : nil, value: progress)
        .accessibilityHidden(true)
    }
}

struct TimelineStep: Identifiable {
    let id = UUID()
    let title: String
    var subtitle: String? = nil
    var done: Bool = false
    var current: Bool = false
}

/// Vertical status timeline (parcel tracking, ride states).
struct BubuTimeline: View {
    let steps: [TimelineStep]

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(steps.enumerated()), id: \.element.id) { index, step in
                HStack(alignment: .top, spacing: 12) {
                    VStack(spacing: 0) {
                        let dot: Color = step.current ? BubuColor.navy
                            : (step.done ? BubuColor.success : BubuColor.textTertiary.opacity(0.5))
                        ZStack {
                            Circle().fill(dot)
                            Circle().strokeBorder(Color.white, lineWidth: 3)
                            if step.done && !step.current {
                                BubuIcon("check", size: 10, tint: .white)
                            }
                        }
                        .frame(width: step.current ? 22 : 18, height: step.current ? 22 : 18)
                        if index < steps.count - 1 {
                            Rectangle()
                                .fill(step.done ? BubuColor.success.opacity(0.5) : BubuColor.textTertiary.opacity(0.3))
                                .frame(width: 2, height: 34)
                        }
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(step.title)
                            .bubuText(.label, color: (step.done || step.current) ? BubuColor.navy : BubuColor.textTertiary)
                        if let subtitle = step.subtitle {
                            Text(subtitle).bubuText(.caption)
                        }
                    }
                    .padding(.bottom, 14)
                    Spacer(minLength: 0)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}

// MARK: - Swipe-back with a hidden navigation bar

/// Keeps the interactive edge-swipe back gesture working although the system nav bar is hidden.
/// Widely used pattern; if Xcode rejects the override in an extension, move it to a UINavigationController subclass.
extension UINavigationController: UIGestureRecognizerDelegate {
    override open func viewDidLoad() {
        super.viewDidLoad()
        interactivePopGestureRecognizer?.delegate = self
    }

    public func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        return viewControllers.count > 1
    }
}
