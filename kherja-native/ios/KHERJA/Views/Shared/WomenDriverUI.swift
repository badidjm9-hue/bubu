import SwiftUI

// Women-driver option UI (backend v3). Reusable, defensive pieces shared by passenger + driver.
// The server enforces everything; the app only offers the choice to eligible profiles and badges requests.
// NOT VERIFIED on a device (no Xcode): layout/RTL unchecked. Logic (visibility, wire) is in Models/BubuV3.swift.

/// "Prefer a woman driver" toggle, shown on ride / parcel confirm ONLY for a female profile when the
/// capability is on (caller decides visibility with `WomenDriver.showPreferenceToggle`). Honest note: longer wait.
struct WomenPreferenceCard: View {
    @Binding var isOn: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Toggle(isOn: $isOn.animation(BubuMotionKit.state)) {
                HStack(spacing: 10) {
                    BubuIcon("verified_user", size: 22, tint: BubuColor.burgundy)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("women.prefer.title")).bubuText(.section)
                        Text(L("women.prefer.subtitle")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
            }
            .tint(BubuColor.blue)
            Text(L("women.prefer.note")).bubuText(.caption, color: BubuColor.textSecondary)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
        .accessibilityElement(children: .contain)
    }
}

/// Small pill shown above the waiting / offers list (passenger) and on queue / offer cards (driver).
struct WomanDriverBadge: View {
    var driverSide: Bool = false

    var body: some View {
        HStack(spacing: 6) {
            BubuIcon("verified_user", size: 14, tint: BubuColor.burgundy)
            Text(L(driverSide ? "women.badge.driver" : "women.badge.passenger"))
                .bubuText(.labelSm, color: BubuColor.burgundy)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .background(Capsule().fill(BubuColor.burgundy.opacity(0.12)))
        .overlay(Capsule().strokeBorder(BubuColor.burgundy.opacity(0.35), lineWidth: 1))
        .accessibilityElement(children: .combine)
    }
}

/// Gender card for the profile (passenger + driver). Self-declared, optional, one-line privacy note.
/// On the driver side it also shows the honest eligibility truth (staff-verified only) when provided.
struct GenderPickerCard: View {
    let selected: Gender?
    /// Driver side: the server's truth — eligible only when staff verified the documents.
    var driverSide: Bool = false
    var eligible: Bool = false
    var verified: Bool = false
    var onSelect: (Gender) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(L("gender.card.title")).bubuText(.section)
            Text(L("gender.card.privacy")).bubuText(.caption, color: BubuColor.textSecondary)
            VStack(spacing: 8) {
                ForEach(Gender.allCases) { g in
                    Button { onSelect(g) } label: {
                        HStack {
                            Text(L(g.labelKey)).bubuText(.body)
                            Spacer()
                            if selected == g { BubuIcon("success_circle", size: 20, tint: BubuColor.blue) }
                        }
                        .padding(.vertical, 12)
                        .padding(.horizontal, 14)
                        .frame(maxWidth: .infinity, minHeight: 48, alignment: .leading)
                        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous),
                                      strong: selected == g)
                    }
                    .buttonStyle(BubuPressStyle())
                }
            }
            if driverSide {
                Text(L(verified && eligible ? "gender.driver.eligible" : "gender.driver.not_verified"))
                    .bubuText(.caption, color: verified && eligible ? BubuColor.blue : BubuColor.textSecondary)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
    }
}
