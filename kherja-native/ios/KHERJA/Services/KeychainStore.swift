import Foundation
import Security

/// Tokens live in the Keychain, never in UserDefaults (Phase 2, I-token fix).
///
/// They are written `ThisDeviceOnly`, so they are not in an iCloud or iTunes backup
/// and cannot be restored onto a second phone: a stolen backup does not hand anyone a
/// live BUBU session. `AfterFirstUnlock` rather than `WhenUnlocked` because push
/// handling and background refresh read the token while the screen is locked.
enum KeychainStore {
    private static let service = "dz.kherja.app.tokens"
    private static let accessible = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly

    static func get(_ key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func set(_ value: String?, for key: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
        ]
        guard let value, let data = value.data(using: .utf8) else {
            SecItemDelete(query as CFDictionary)
            return
        }
        // Re-assert the protection class on update too: an item written by an older
        // build defaulted to WhenUnlocked (backed up), and this moves it off the backup.
        let attrs: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: accessible,
        ]
        if SecItemUpdate(query as CFDictionary, attrs as CFDictionary) != errSecSuccess {
            var add = query
            add[kSecValueData as String] = data
            add[kSecAttrAccessible as String] = accessible
            SecItemAdd(add as CFDictionary, nil)
        }
    }

    static func delete(_ key: String) { set(nil, for: key) }
}
