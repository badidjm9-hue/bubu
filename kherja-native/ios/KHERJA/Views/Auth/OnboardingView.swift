import SwiftUI

/// Onboarding (Stitch P05/P06 + design board, row 1 screen 2): a 3-page
/// flow — 1. the approved car welcome ("Welcome to BuBu", car hero,
/// Get Started) — 2. Delivery (P05: moto food + courier) — 3. Parcels
/// (P06: 4-digit PIN handover) — then Allow location access. Skip on
/// pages 2–3 jumps to the location step; Next advances; Get Started on
/// the parcels page goes to the location step. The car first page is
/// kept exactly as approved. Stitch's "transparent per-kilometer
/// pricing" line is NOT copied: there is no per-km fare — the delivery
/// page says transparent pricing only.
///
/// Premium restyle (Phase 3): car hero in a 3D glow card, BubuType scale,
/// blue-gradient primary pill, frosted secondary pill. The location
/// sub-step keeps honest permission copy — the app works without it,
/// location only finds nearby drivers and sets the pickup.
struct OnboardingView: View {
    var onFinished: () -> Void
    @State private var page = 0
    @State private var showLocation = false
    @StateObject private var location = LocationService()

    /// 0 welcome (approved car page), 1 delivery (P05), 2 parcels (P06).
    private var pageCount: Int { 3 }

    var body: some View {
        NavigationStack {
            ZStack {
                BubuGradient.sky
                    .ignoresSafeArea()
                if showLocation {
                    // Allow location access (board, row 1 last screen).
                    VStack(spacing: BubuSpacing.section) {
                        Spacer()
                        BubuGlassCard {
                            VStack(spacing: 12) {
                                Image(systemName: "location.fill")
                                    .font(.system(size: 44))
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 88, height: 88)
                                    .background(KHERJAColor.softBlue, in: Circle())
                                Text(L("onboarding.location.title"))
                                    .font(BubuType.title)
                                    .multilineTextAlignment(.center)
                                Text(L("onboarding.location.subtitle"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                            }
                            .frame(maxWidth: .infinity)
                        }
                        Spacer()
                        BubuPrimaryButton(label: L("onboarding.location.allow")) {
                            location.requestPermission()
                            onFinished()
                        }
                        BubuSecondaryButton(label: L("onboarding.location.not_now")) {
                            onFinished()
                        }
                    }
                    .padding(BubuSpacing.screen)
                } else {
                    VStack(spacing: BubuSpacing.cardGap) {
                        // Skip (P05/P06): jumps straight to the location step.
                        HStack {
                            Spacer()
                            BubuTextButton(label: L("common.skip")) {
                                BubuMotion.animate { showLocation = true }
                            }
                        }
                        Spacer()
                        switch page {
                        case 1:
                            OnboardingDeliveryPage()
                        case 2:
                            OnboardingParcelsPage()
                        default:
                            OnboardingWelcomePage()
                        }
                        Spacer()
                        // Page dots (P05/P06 show progress through the flow).
                        HStack(spacing: 6) {
                            ForEach(0..<pageCount, id: \.self) { index in
                                Circle()
                                    .fill(index == page ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray)
                                    .frame(width: index == page ? 10 : 8, height: index == page ? 10 : 8)
                            }
                        }
                        .accessibilityLabel("\(page + 1) / \(pageCount)")
                        if page == 2 {
                            BubuPrimaryButton(label: L("onboarding.get_started")) {
                                BubuMotion.animate { showLocation = true }
                            }
                        } else {
                            BubuPrimaryButton(label: L("onboarding.next")) {
                                BubuMotion.animate { page += 1 }
                            }
                        }
                        .padding(.bottom, 16)
                    }
                    .padding(BubuSpacing.screen)
                }
            }
        }
    }
}

/// Page 1 — the approved welcome screen (kept exactly as previewed):
/// car hero + "Welcome to BuBu" + "Ride, order and deliver with ease".
private struct OnboardingWelcomePage: View {
    var body: some View {
        VStack(spacing: BubuSpacing.cardGap) {
            BubuCarHeroCard()
                .frame(maxWidth: 340)
                .accessibilityLabel("BUBU")
            Text(L("onboarding.welcome.title")).font(BubuType.screenTitle)
                .multilineTextAlignment(.center)
            Text(L("onboarding.welcome.subtitle"))
                .font(BubuType.subheadline).foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
    }
}

/// Page 2 — Stitch P05 Onboarding: Delivery. Moto food + courier, with
/// the two service chips from the reference.
private struct OnboardingDeliveryPage: View {
    var body: some View {
        VStack(spacing: BubuSpacing.cardGap) {
            BubuGlassCard {
                HStack(spacing: 16) {
                    Image(systemName: "takeoutbag.and.cup.and.straw.fill")
                        .font(.system(size: 36))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 72, height: 72)
                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 16))
                    Image(systemName: "shippingbox.fill")
                        .font(.system(size: 36))
                        .foregroundStyle(KHERJAColor.burgundy)
                        .frame(width: 72, height: 72)
                        .background(KHERJAColor.lightBurgundy, in: RoundedRectangle(cornerRadius: 16))
                }
                .frame(maxWidth: .infinity)
            }
            Text(L("onboarding.delivery.title")).font(BubuType.screenTitle)
                .multilineTextAlignment(.center)
            Text(L("onboarding.delivery.subtitle"))
                .font(BubuType.subheadline).foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            HStack(spacing: 8) {
                ForEach([L("onboarding.delivery.chip_food"), L("onboarding.delivery.chip_courier")], id: \.self) { chip in
                    Text(chip)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(KHERJAColor.royalBlue.opacity(0.12), in: Capsule())
                }
            }
        }
    }
}

/// Page 3 — Stitch P06 Onboarding: Parcels. 4-digit PIN handover,
/// shown as four digit dots (the PIN itself is per-parcel, PIN-only,
/// never a QR/barcode scan).
private struct OnboardingParcelsPage: View {
    var body: some View {
        VStack(spacing: BubuSpacing.cardGap) {
            BubuGlassCard {
                VStack(spacing: 12) {
                    Image(systemName: "shippingbox.fill")
                        .font(.system(size: 36))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 72, height: 72)
                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 16))
                    HStack(spacing: 10) {
                        ForEach(0..<4, id: \.self) { _ in
                            Text("•")
                                .font(.system(size: 32, weight: .bold))
                                .foregroundStyle(KHERJAColor.royalBlue)
                                .frame(width: 44, height: 52)
                                .background(Color.white, in: RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    Text(L("parcel.pin.label"))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity)
            }
            Text(L("onboarding.parcel.title")).font(BubuType.screenTitle)
                .multilineTextAlignment(.center)
            Text(L("onboarding.parcel.detail"))
                .font(BubuType.subheadline).foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
    }
}
