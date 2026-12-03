import Foundation

// Multi-driver negotiation endpoints. Poll the passenger list every 2-3 s; use `expected_version` for optimistic locking.

private struct FareBody: Encodable {
    var fareDZD: Int?
    var expectedVersion: Int?
    enum CodingKeys: String, CodingKey { case fareDZD = "fare_dzd", expectedVersion = "expected_version" }
}
private struct MineResponse: Decodable { var data: [DriverOfferThread] }

extension APIClient {
    /// Passenger: every driver's thread on the ride (a driver sees only his own).
    func rideDriverOffers(rideId: UUID) async throws -> DriverOffersResponse {
        try await request("rides/\(rideId.uuidString)/driver-offers")
    }

    /// Driver: open a thread. `fare == nil` accepts the passenger's fare as-is (thread becomes `driver_accepted`).
    func createDriverOffer(rideId: UUID, fareDZD: Int?) async throws -> DriverOfferThread {
        try await request("rides/\(rideId.uuidString)/driver-offers", method: "POST",
                          body: FareBody(fareDZD: fareDZD, expectedVersion: nil), idempotencyKey: UUID().uuidString)
    }

    func myDriverOffers() async throws -> [DriverOfferThread] {
        let page: MineResponse = try await request("driver-offers/mine")
        return page.data
    }

    func counterDriverOffer(id: String, fareDZD: Int, expectedVersion: Int?) async throws -> DriverOfferThread {
        try await request("driver-offers/\(id)/counter", method: "POST",
                          body: FareBody(fareDZD: fareDZD, expectedVersion: expectedVersion), idempotencyKey: UUID().uuidString)
    }

    /// Driver agrees to the passenger's counter (-> driver_accepted).
    func driverAcceptsOffer(id: String, expectedVersion: Int?) async throws -> DriverOfferThread {
        try await request("driver-offers/\(id)/accept", method: "POST",
                          body: FareBody(fareDZD: nil, expectedVersion: expectedVersion), idempotencyKey: UUID().uuidString)
    }

    /// Passenger confirms this driver's current price: creates the trip and closes every other thread (409 if another won).
    func passengerAcceptsOffer(id: String, expectedVersion: Int?) async throws -> DriverOfferAcceptResponse {
        try await request("driver-offers/\(id)/accept", method: "POST",
                          body: FareBody(fareDZD: nil, expectedVersion: expectedVersion), idempotencyKey: UUID().uuidString)
    }

    func rejectDriverOffer(id: String, expectedVersion: Int?) async throws -> DriverOfferThread {
        try await request("driver-offers/\(id)/reject", method: "POST",
                          body: FareBody(fareDZD: nil, expectedVersion: expectedVersion), idempotencyKey: UUID().uuidString)
    }
}
