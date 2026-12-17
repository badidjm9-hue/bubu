import Foundation

// Driver wallet V3 + profile edit endpoints (design/CONTRACTS_V2.md section 8). Same pipeline as every other call
// (auth, refresh, offline guard, X-Bubu-App). NOT VERIFIED against a live server from iOS.

/// `GET /drivers/me`: only the city is read here (the shared Driver model does not carry it).
struct DriverCityProbe: Decodable {
    var city: String?
    private enum CodingKeys: String, CodingKey { case city }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        city = c.bubuString(.city)
    }
}

extension APIClient {
    // MARK: Wallet (`/drivers/wallet/...`)

    func walletSummary() async throws -> WalletSummary {
        try await request("drivers/wallet")
    }

    func walletLedger(cursor: String?, limit: Int = 20) async throws -> WalletLedgerPage {
        var query: [String: String] = ["limit": String(limit)]
        if let cursor = cursor, !cursor.isEmpty { query["cursor"] = cursor }
        return try await request("drivers/wallet/ledger", query: query)
    }

    func walletPackages() async throws -> WalletPackages {
        try await request("drivers/wallet/packages")
    }

    func walletInstructions() async throws -> WalletInstructions {
        try await request("drivers/wallet/topup-instructions")
    }

    func walletTopups() async throws -> WalletTopupList {
        try await request("drivers/wallet/topups")
    }

    /// `POST /drivers/wallet/topups` (multipart): `method`, `package_id` (when a package was chosen), `amount_dzd`,
    /// `reference`, `proof` (JPEG). `idempotencyKey` is chosen once per ATTEMPT by the caller so a retry never double-submits.
    func submitWalletTopup(method: String, amountDZD: Int, packageId: String?, reference: String,
                           proof: Data, idempotencyKey: String) async throws -> WalletTopup {
        var fields: [(name: String, value: String)] = [("method", method), ("amount_dzd", String(amountDZD))]
        if let packageId = packageId, !packageId.isEmpty { fields.append(("package_id", packageId)) }
        fields.append(("reference", reference))
        let file: (field: String, fileName: String, mime: String, data: Data)? =
            (field: "proof", fileName: "proof.jpg", mime: "image/jpeg", data: proof)
        return try await sendMultipart("drivers/wallet/topups", fields: fields, file: file, idempotencyKey: idempotencyKey)
    }

    // MARK: Profile edit (`PATCH /users/me`, `PATCH /drivers/me`)

    func driverCity() async throws -> String? {
        let probe: DriverCityProbe = try await request("drivers/me")
        return probe.city
    }

    /// Only the supplied fields are sent (nil is omitted, never sent as "").
    func patchMyProfile(fullName: String?, email: String?) async throws -> User {
        var body: [String: AnyEncodableValue] = [:]
        if let fullName = fullName { body["full_name"] = .string(fullName) }
        if let email = email { body["email"] = .string(email) }
        return try await request("users/me", method: "PATCH", body: body)
    }

    func patchDriverCity(_ city: String) async throws {
        let _: EmptyResponse = try await request("drivers/me", method: "PATCH", body: ["city": city])
    }
}
