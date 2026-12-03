import SwiftUI

/// Saved places: add / edit / delete (home, work, other) against
/// `GET/POST/PATCH/DELETE /users/me/addresses`.
struct SavedPlacesView: View {
    @StateObject private var vm = SavedPlacesViewModel()
    @State private var showEditor = false

    /// Stitch P59 reference places (Hay Hydra home, Bab Ezzouar work,
    /// El Biar family): offered as one-tap suggestions that prefill the
    /// real editor — they only become saved places when the user saves
    /// them through `POST /users/me/addresses`. Nothing is faked as
    /// already saved.
    private var suggestedPlaces: [(label: SavedAddress.Label, name: String, address: String)] {
        [
            (.home, L("places.label.home"), L("places.reference.home")),
            (.work, L("places.label.work"), L("places.reference.work")),
            (.other, L("places.label.family"), L("places.reference.family")),
        ]
    }

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    if vm.places.isEmpty {
                        Text(L("places.empty")).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        // Stitch P59 suggested places.
                        BubuSectionHeader(text: L("places.suggested"))
                        Text(L("places.suggested_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        ForEach(suggestedPlaces, id: \.address) { suggested in
                            BubuCard {
                                HStack {
                                    Image(systemName: suggested.label == .home ? "house.fill"
                                          : suggested.label == .work ? "briefcase.fill" : "heart.fill")
                                        .foregroundStyle(KHERJAColor.royalBlue)
                                        .frame(width: 40, height: 40)
                                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                    VStack(alignment: .leading) {
                                        Text(suggested.name).font(BubuType.section)
                                        Text(suggested.address).font(BubuType.subheadline).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button(L("places.add")) {
                                        vm.startAdd()
                                        vm.label = suggested.label
                                        vm.name = suggested.name
                                        vm.addressText = suggested.address
                                        showEditor = true
                                    }
                                    .buttonStyle(BubuCompactSecondaryButtonStyle())
                                }
                            }
                        }
                    }
                    ForEach(vm.places) { place in
                        BubuCard {
                            HStack {
                                Image(systemName: place.label == .home ? "house.fill"
                                      : place.label == .work ? "briefcase.fill" : "mappin.circle.fill")
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 40, height: 40)
                                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading) {
                                    Text(place.name ?? L(place.label.labelKey)).font(BubuType.section)
                                    Text(place.addressText).font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button(L("places.edit")) {
                                    vm.startEdit(place)
                                    showEditor = true
                                }
                                .buttonStyle(BubuCompactSecondaryButtonStyle())
                            }
                        }
                    }
                }
                .padding(BubuSpacing.screen)
            }
            BubuPrimaryButton(label: L("places.add"),
                              action: { vm.startAdd(); showEditor = true },
                              isEnabled: NetworkMonitor.shared.isOnline)
                .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("places.title"))
        .task { await vm.refresh() }
        .sheet(isPresented: $showEditor) {
            SavedPlaceEditorView(vm: vm, isPresented: $showEditor)
        }
    }
}

struct SavedPlaceEditorView: View {
    @ObservedObject var vm: SavedPlacesViewModel
    @Binding var isPresented: Bool

    var body: some View {
        NavigationStack {
            Form {
                Picker(L("places.label"), selection: $vm.label) {
                    ForEach(SavedAddress.Label.allCases) { label in
                        Text(L(label.labelKey)).tag(label)
                    }
                }
                .pickerStyle(.segmented)
                TextField(L("places.name"), text: $vm.name).textFieldStyle(BubuTextFieldStyle())
                TextField(L("places.address"), text: $vm.addressText).textFieldStyle(BubuTextFieldStyle())
                Button(L("places.use_location")) {
                    vm.useCurrentLocation()
                }
                .buttonStyle(BubuSecondaryButtonStyle())
                .accessibilityLabel(L("places.use_location"))
                if vm.latitude != nil, vm.longitude != nil {
                    Text(L("places.location_captured")).font(.caption).foregroundStyle(.secondary)
                }
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                Button(L("places.save")) {
                    Task {
                        if await vm.save() { isPresented = false }
                    }
                }
                .kherjaPrimaryButton()
                .disabled(!vm.canSave)
            }
            .bubuScreenBackground()
            .navigationTitle(L("places.edit_title"))
        }
    }
}
