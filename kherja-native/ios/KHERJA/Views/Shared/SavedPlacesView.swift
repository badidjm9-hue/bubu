import SwiftUI

/// Saved places: add / edit / delete (home, work, other) against
/// `GET/POST/PATCH/DELETE /users/me/addresses`.
struct SavedPlacesView: View {
    @StateObject private var vm = SavedPlacesViewModel()
    @State private var showEditor = false

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                if vm.places.isEmpty {
                    Text(L("places.empty")).foregroundStyle(.secondary)
                }
                ForEach(vm.places) { place in
                    HStack {
                        Image(systemName: place.label == .home ? "house.fill"
                              : place.label == .work ? "briefcase.fill" : "mappin.circle.fill")
                            .foregroundStyle(KHERJAColor.royalBlue)
                        VStack(alignment: .leading) {
                            Text(place.name ?? L(place.label.labelKey)).font(.headline)
                            Text(place.addressText).font(.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button(L("places.edit")) {
                            vm.startEdit(place)
                            showEditor = true
                        }
                        .font(.subheadline)
                    }
                }
                .onDelete { indexSet in
                    for index in indexSet {
                        Task { await vm.delete(vm.places[index]) }
                    }
                }
            }
            Button {
                vm.startAdd()
                showEditor = true
            } label: {
                Label(L("places.add"), systemImage: "plus")
            }
            .kherjaPrimaryButton()
            .padding()
            .disabled(!NetworkMonitor.shared.isOnline)
        }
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
                TextField(L("places.name"), text: $vm.name).textFieldStyle(.roundedBorder)
                TextField(L("places.address"), text: $vm.addressText).textFieldStyle(.roundedBorder)
                Button(L("places.use_location")) {
                    vm.useCurrentLocation()
                }
                .buttonStyle(.bordered)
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
            .navigationTitle(L("places.edit_title"))
        }
    }
}
