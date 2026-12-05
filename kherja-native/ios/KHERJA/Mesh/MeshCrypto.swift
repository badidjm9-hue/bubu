import Foundation

/// Envelope signing / verification (ECDSA P-256 / SHA-256, DER, base64) with the device key from DeviceKeyStore
/// (Secure Enclave when available). Interoperable with Android `MeshCrypto` (SHA256withECDSA, X.509 SPKI keys).
/// CryptoKit is used inside DeviceKeyStore behind `#if canImport(CryptoKit)`; without it signing returns nil and
/// verification fails closed. NOT VERIFIED on device (needs macOS): CryptoKit/Secure Enclave behaviour.
enum MeshCrypto {
    /// Returns a copy carrying the origin public key and the signature (hop_count untouched), or nil if no key.
    static func sign(_ unsigned: MeshEnvelope) -> MeshEnvelope? {
        guard let spki = DeviceKeyStore.publicKeySPKIBase64 else { return nil }
        var withKey = unsigned
        withKey.originPublicKey = spki
        withKey.signature = ""
        guard let sig = DeviceKeyStore.signBase64(withKey.signingInput) else { return nil }
        withKey.signature = sig
        return withKey
    }

    /// Offline INTEGRITY check against the key carried in the envelope. Proves "not modified since signed by that
    /// key" — NOT that the key belongs to a BUBU-verified driver (no backend-issued certificates in v1).
    static func verify(_ e: MeshEnvelope) -> Bool {
        guard let key = e.originPublicKey, !e.signature.isEmpty else { return false }
        return DeviceKeyStore.verify(signatureBase64: e.signature, message: e.signingInput, publicKeySPKIBase64: key)
    }
}
