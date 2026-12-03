import SwiftUI

// P60 Saved locations (GET/POST/PATCH/DELETE /users/me/addresses). NOT VERIFIED (needs macOS).

struct SavedPlacesView: View {
    @StateObject private var vm = SavedPlacesViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var showEditor = false
    @State private var pendingDelete: SavedAddress?
    @State private var showDeleteDialog = false

    private func icon(_ place: SavedAddress) -> String {
        switch place.label {
        case .home: return "home"
        case .work: return "business"
        default: return "favorites"
        }
    }

    var body: some View {
        BubuScreen(title: L("places.title")) {
            OfflineBanner()
            if vm.isLoading && vm.places.isEmpty {
                SkeletonList(count: 3)
            } else if vm.places.isEmpty {
                EmptyState(title: L("places.empty"), message: L("places.empty_body"), illustration: "map_pin")
            } else {
                ForEach(vm.places) { place in
                    GlassListRow(title: place.name ?? L(place.label.labelKey), subtitle: place.addressText,
                                 icon: icon(place)) {
                        HStack(spacing: 4) {
                            GlassIconButton("edit", size: 40, accessibilityText: L("places.edit")) {
                                vm.startEdit(place)
                                showEditor = true
                            }
                            GlassIconButton("trash", size: 40, accessibilityText: L("places.delete"), tint: BubuColor.burgundy) {
                                pendingDelete = place
                                showDeleteDialog = true
                            }
                        }
                    }
                }
            }
            if let error = vm.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
        }
        .bubuFooter {
            BubuButton(L("places.add"), enabled: monitor.isOnline, leadingIcon: "plus") {
                vm.startAdd()
                showEditor = true
            }
        }
        .bubuDialog(isPresented: $showDeleteDialog, title: L("places.delete"), message: L("places.delete_confirm"),
                    icon: "trash", confirmTitle: L("places.delete"), dismissTitle: L("common.cancel"),
                    destructive: true) {
            if let place = pendingDelete { Task { await vm.delete(place) } }
        }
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
            BubuScreen(title: L("places.edit_title"), showsBack: false, trailingIcon: "close",
                       trailingLabel: L("common.close"), onTrailing: { isPresented = false }) {
                BubuSegmentedTabs(tabs: SavedAddress.Label.allCases.map { L($0.labelKey) },
                                  selected: Binding(
                                    get: { SavedAddress.Label.allCases.firstIndex(of: vm.label) ?? 0 },
                                    set: { vm.label = SavedAddress.Label.allCases[$0] }))
                GlassCard(strong: true) {
                    VStack(spacing: 14) {
                        BubuTextField(L("places.name"), text: $vm.name, label: L("places.name"), leadingIcon: "favorites")
                        BubuTextField(L("places.address"), text: $vm.addressText, label: L("places.address"),
                                      leadingIcon: "pickup_location", contentType: .fullStreetAddress)
                        BubuButton(L("places.use_location"), style: .glass, leadingIcon: "location_permission",
                                   height: 48) { vm.useCurrentLocation() }
                        if vm.latitude != nil, vm.longitude != nil {
                            Text(L("places.location_captured")).bubuText(.caption)
                        }
                    }
                }
                if let error = vm.errorMessage {
                    BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
                }
            }
            .bubuFooter {
                BubuButton(L("places.save"), enabled: vm.canSave) {
                    Task { if await vm.save() { isPresented = false } }
                }
            }
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}
