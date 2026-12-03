import Foundation

// Driver endpoints added for the BUBU redesign (commission, history, unified queue, goods/food
// status). All use the shared `request` pipeline (auth, refresh, offline guard).

private struct StatusBody: Encodable { var status: String }
private struct PinBody: Encodable { var pin: String }

extension APIClient {
    // MARK: Requests queue (rides + parcels + goods, with commission_blocked)

    func incomingRequestsPage() async throws -> DriverRequestsPage {
        try await request("drivers/requests")
    }

    /// Accept a parcel / goods queue item. The server answers with the parcel / goods object,
    /// not a Trip, so the body is ignored (`EmptyResponse`).
    func acceptQueuedDelivery(id: UUID, idempotencyKey: String) async throws -> EmptyResponse {
        try await request("drivers/requests/\(id.uuidString)/accept", method: "POST",
                          body: [:] as [String: String], idempotencyKey: idempotencyKey)
    }

    // MARK: Commission (`/drivers/commission/...`)

    func driverCommission() async throws -> DriverCommissionSummary {
        try await request("drivers/commission")
    }
    func commissionSettlements() async throws -> [CommissionSettlement] {
        let page: CommissionListResponse<CommissionSettlement> = try await request("drivers/commission/settlements")
        return page.data
    }
    func commissionSettlement(id: String) async throws -> CommissionSettlement {
        try await request("drivers/commission/settlements/\(id)")
    }
    func commissionPayments() async throws -> [CommissionPayment] {
        let page: CommissionListResponse<CommissionPayment> = try await request("drivers/commission/payments")
        return page.data
    }

    // MARK: History

    func driverHistory(kind: String = "all") async throws -> [DriverHistoryItem] {
        let page: CommissionListResponse<DriverHistoryItem> = try await request("drivers/history", query: ["kind": kind])
        return page.data
    }

    // MARK: Goods / food courier status (PIN confirm is separate and PIN-only)

    func goodsDeliveryStatus(id: UUID, status: String) async throws -> GoodsDelivery {
        try await request("goods-deliveries/\(id.uuidString)/status", method: "POST",
                          body: StatusBody(status: status), idempotencyKey: UUID().uuidString)
    }
    func confirmGoodsDelivery(id: UUID, pin: String) async throws -> GoodsDelivery {
        try await request("goods-deliveries/\(id.uuidString)/confirm-delivery", method: "POST",
                          body: PinBody(pin: pin), idempotencyKey: UUID().uuidString)
    }
    /// Courier claims a placed food order (`POST /food-orders/{id}/accept`).
    func acceptFoodOrder(id: UUID) async throws -> FoodOrder {
        try await request("food-orders/\(id.uuidString)/accept", method: "POST",
                          body: [:] as [String: String], idempotencyKey: UUID().uuidString)
    }
    func foodOrderStatus(id: UUID, status: String) async throws -> FoodOrder {
        try await request("food-orders/\(id.uuidString)/status", method: "PATCH",
                          body: StatusBody(status: status), idempotencyKey: UUID().uuidString)
    }
}
