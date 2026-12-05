import Foundation
import Security
#if canImport(CryptoKit)
import CryptoKit
#endif

/// Per-device ECDSA P-256 signing key (contracts §1 offline PIN confirmations, §3 mesh envelopes).
///
/// - Secure Enclave when available (`SecureEnclave.isAvailable`, real devices): the private key never leaves the
///   enclave; only its opaque `dataRepresentation` blob is kept in the Keychain.
/// - Otherwise (Simulator / no enclave): a software `P256.Signing.PrivateKey`, raw bytes in the Keychain
///   (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never synced to iCloud).
/// Public key = SPKI DER (`derRepresentation`), base64 → `POST /devices/keys {device_id, public_key_spki_b64}`.
/// Signature = DER ECDSA over SHA-256 of the message (CryptoKit hashes with SHA-256 for P256 `signature(for:)`).
/// NOT VERIFIED (needs macOS + a device): Secure Enclave behaviour, Keychain accessibility.
enum DeviceKeyStore {
    private static let service = "dz.bubu.devicekey"
    private static let keyAccount = "p256.signing"
    private static let kindAccount = "p256.kind"          // "se" | "sw"
    private static let deviceIdAccount = "device.id"

    /// Stable per-install device id (Keychain, this device only).
    static var deviceId: String {
        if let existing = read(deviceIdAccount).flatMap({ String(data: $0, encoding: .utf8) }), !existing.isEmpty {
            return existing
        }
        let id = UUID().uuidString.lowercased()
        write(Data(id.utf8), account: deviceIdAccount)
        return id
    }

    /// True when the key lives in the Secure Enclave (shown on the Mesh hub: "Hardware-backed key").
    static var isHardwareBacked: Bool {
        _ = publicKeySPKIBase64
        return read(kindAccount).flatMap { String(data: $0, encoding: .utf8) } == "se"
    }

    #if canImport(CryptoKit)
    private enum Key {
        case enclave(SecureEnclave.P256.Signing.PrivateKey)
        case software(P256.Signing.PrivateKey)

        var publicKey: P256.Signing.PublicKey {
            switch self {
            case .enclave(let k): return k.publicKey
            case .software(let k): return k.publicKey
            }
        }

        func sign(_ data: Data) throws -> P256.Signing.ECDSASignature {
            switch self {
            case .enclave(let k): return try k.signature(for: data)
            case .software(let k): return try k.signature(for: data)
            }
        }
    }

    private static let lock = NSLock()
    private static var cached: Key?

    private static func loadOrCreate() -> Key? {
        lock.lock(); defer { lock.unlock() }
        if let cached { return cached }
        let kind = read(kindAccount).flatMap { String(data: $0, encoding: .utf8) }
        if let blob = read(keyAccount) {
            if kind == "se", let k = try? SecureEnclave.P256.Signing.PrivateKey(dataRepresentation: blob) {
                cached = .enclave(k); return cached
            }
            if kind == "sw", let k = try? P256.Signing.PrivateKey(rawRepresentation: blob) {
                cached = .software(k); return cached
            }
        }
        if SecureEnclave.isAvailable, let k = try? SecureEnclave.P256.Signing.PrivateKey() {
            write(k.dataRepresentation, account: keyAccount)
            write(Data("se".utf8), account: kindAccount)
            cached = .enclave(k)
        } else {
            let k = P256.Signing.PrivateKey()
            write(k.rawRepresentation, account: keyAccount)
            write(Data("sw".utf8), account: kindAccount)
            cached = .software(k)
        }
        return cached
    }

    static var publicKeySPKIBase64: String? {
        loadOrCreate()?.publicKey.derRepresentation.base64EncodedString()
    }

    /// base64 DER ECDSA P-256 / SHA-256 signature, or nil when no key could be created.
    static func signBase64(_ message: Data) -> String? {
        guard let key = loadOrCreate(), let sig = try? key.sign(message) else { return nil }
        return sig.derRepresentation.base64EncodedString()
    }

    /// Verifies a DER signature against an SPKI public key (mesh receivers: integrity check only).
    static func verify(signatureBase64: String, message: Data, publicKeySPKIBase64: String) -> Bool {
        guard let sigData = Data(base64Encoded: signatureBase64),
              let keyData = Data(base64Encoded: publicKeySPKIBase64),
              let key = try? P256.Signing.PublicKey(derRepresentation: keyData),
              let sig = try? P256.Signing.ECDSASignature(derRepresentation: sigData) else { return false }
        return key.isValidSignature(sig, for: message)
    }

    /// Short fingerprint for UI ("Key 3f9a…").
    static var fingerprint: String? {
        guard let spki = loadOrCreate()?.publicKey.derRepresentation else { return nil }
        return SHA256.hash(data: spki).prefix(4).map { String(format: "%02x", $0) }.joined()
    }
    #else
    static var publicKeySPKIBase64: String? { nil }
    static func signBase64(_ message: Data) -> String? { nil }
    static func verify(signatureBase64: String, message: Data, publicKeySPKIBase64: String) -> Bool { false }
    static var fingerprint: String? { nil }
    #endif

    // MARK: Keychain

    private static func read(_ account: String) -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess else { return nil }
        return item as? Data
    }

    private static func write(_ data: Data, account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
        var add = query
        add[kSecValueData as String] = data
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(add as CFDictionary, nil)
    }
}
