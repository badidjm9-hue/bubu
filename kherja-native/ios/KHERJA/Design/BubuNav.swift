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

/// Floating glass nav (purple stage): white 90 % + thin material, lavender edge, 32 pt corners, 74 pt tall.
/// Each item is an icon in a 38 pt tint circle with a 12 pt label; the active circle is deep purple with a white icon
/// and SLIDES to the tapped item with spring.sheet (matchedGeometryEffect). Reduce Motion: it jumps.
/// The bar rises once on first appearance. Layout: centred, page margins on both sides.
struct BubuBottomBar: View {
    let items: [BubuNavItem]
    let selectedKey: String
    let onSelect: (String) -> Void
    @Namespace private var indicator
    @State private var risen = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 32, style: .continuous)
        HStack(spacing: 0) {
            ForEach(items) { item in
                let selected = item.key == selectedKey
                Button(action: {
                    guard item.key != selectedKey else { return }
                    BubuHaptics.tap()
                    if reduceMotion {
                        onSelect(item.key)
                    } else {
                        withAnimation(BubuStageMotion.sheet) { onSelect(item.key) }
                    }
                }) {
                    VStack(spacing: 3) {
                        ZStack(alignment: .topTrailing) {
                            ZStack {
                                Circle().fill(BubuColor.tint)
                                Circle().strokeBorder(BubuColor.lavender, lineWidth: 1)
                                if selected {
                                    Circle().fill(BubuColor.stageDeep)
                                        .overlay(Circle().strokeBorder(Color.white.opacity(0.25), lineWidth: 1))
                                        .shadow(color: BubuColor.stageDeep.opacity(0.45), radius: 8, x: 0, y: 8)
                                        .matchedGeometryEffect(id: "bubu-nav-active", in: indicator)
                                }
                                BubuIcon(item.icon, size: 18, tint: selected ? .white : BubuColor.stageDeep, filled: selected)
                            }
                            .frame(width: 38, height: 38)
                            if item.badge > 0 {
                                BubuBadge(count: item.badge).offset(x: 6, y: -4)
                            }
                        }
                        Text(item.label)
                            .font(BubuFont.font(size: 12, weight: 600, arabic: false))
                            .foregroundColor(selected ? BubuColor.stageDeep : BubuColor.textSecondary)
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
        .padding(.horizontal, 4)
        .frame(height: 74)
        .background(shape.fill(Color.white.opacity(0.9)))
        .background(shape.fill(.ultraThinMaterial))
        .overlay(shape.strokeBorder(BubuColor.lavender.opacity(0.95), lineWidth: 1))
        .shadow(color: BubuColor.stageDeep.opacity(0.22), radius: 20, x: 0, y: 18)
        // The bar springs up from below on first appearance (spring.sheet).
        .offset(y: risen || reduceMotion ? 0 : 120)
        .opacity(risen || reduceMotion ? 1 : 0)
        .onAppear {
            guard !risen, !reduceMotion else { return }
            withAnimation(BubuStageMotion.sheet.delay(0.2)) { risen = true }
        }
        .frame(maxWidth: 520)
        .frame(maxWidth: .infinity, alignment: .center)
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .animation(reduceMotion ? nil : BubuStageMotion.sheet, value: selectedKey)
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

/// Stage top bar on white sheets: lavender back circle · bold title · optional trailing glass circle.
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
                BubuCircleButton("arrow_back", style: .lavender, mirror: true, accessibilityText: L("common.back"),
                                 action: onBack)
            }
            VStack(alignment: .leading, spacing: 2) {
                // Short subtitles read as the board's Space Mono eyebrow above the title; sentences stay below it.
                if let subtitle = subtitle, subtitle.count <= 28 {
                    BubuEyebrow(subtitle)
                }
                Text(title).bubuText(.heading, color: BubuColor.ink).lineLimit(2).minimumScaleFactor(0.8)
                if let subtitle = subtitle, subtitle.count > 28 {
                    Text(subtitle).bubuText(.bodySm).lineLimit(2)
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
                .padding(.horizontal, 20)
                .padding(.top, 10)
                .padding(.bottom, 14)
                .frame(maxWidth: .infinity)
                .background(Color.white.opacity(0.96).ignoresSafeArea(edges: .bottom))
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

/// Board `.seg`: lavender capsule, the active segment is a deep purple pill that slides (spring.sheet).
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
                    if reduceMotion { selected = index } else { withAnimation(BubuStageMotion.sheet) { selected = index } }
                }) {
                    Text(label)
                        .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                        .foregroundColor(isSelected ? .white : BubuColor.stageDeep)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background {
                            if isSelected {
                                Capsule().fill(BubuColor.stageDeep)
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
        .background(Capsule().fill(BubuColor.lavender))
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
                Capsule().fill(BubuColor.lavender).frame(height: 4)
                Capsule().fill(BubuColor.electric).frame(width: max(0, w * p), height: 4)
                Circle().fill(Color.white).frame(width: 16, height: 16)
                    .overlay(Circle().strokeBorder(BubuColor.stageDeep, lineWidth: 4))
                HStack {
                    Spacer()
                    Circle().fill(BubuColor.stageDeep).frame(width: 18, height: 18)
                        .overlay(Circle().fill(BubuColor.lime).frame(width: 7, height: 7))
                }
                ZStack {
                    Circle().fill(BubuColor.lime)
                    BubuIcon(icon, size: 20, tint: BubuColor.stageDeep)
                }
                .frame(width: puck, height: puck)
                .shadow(color: BubuColor.stageDeep.opacity(0.3), radius: 6, x: 0, y: 4)
                .padding(.leading, (w - puck) * p)
            }
            .frame(maxHeight: .infinity)
        }
        .frame(height: 36)
        .animation(BubuMotion.animationsEnabled ? BubuStageMotion.long : nil, value: progress)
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
                        let dot: Color = step.current ? BubuColor.electric
                            : (step.done ? BubuColor.stageDeep : BubuColor.lavender)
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
                                .fill(step.done ? BubuColor.lilac : BubuColor.lavender)
                                .frame(width: 2, height: 34)
                        }
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(step.title)
                            .bubuText(.label, color: (step.done || step.current) ? BubuColor.ink : BubuColor.textTertiary)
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
