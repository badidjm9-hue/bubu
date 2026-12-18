import Foundation

// BUBU iOS — pure-logic tests that run on Linux with swiftc (no Xcode, no CryptoKit, no CoreBluetooth).
// Build + run: ios/LinuxTests/run.sh  (compiles the pure files from ios/KHERJA together with this file, both flavors).
// Covers: mesh envelope JSON/canonical input (Android wire format), validator, SHA-256 + device tag, CRC32, dedup LRU,
// rate limit, GATT chunking/reassembly (13-byte header), frames + HELLO, relay policy/engine, request state machine,
// PIN policy, offline confirmation canonical message + durable store, SOS models, app flavor.
// Does NOT cover: ECDSA signing (CryptoKit — signature checks are injected here), BLE radio behaviour, SwiftUI.

var passed = 0
var failed = 0
func check(_ cond: @autoclosure () -> Bool, _ name: String, line: Int = #line) {
    if cond() { passed += 1; print("PASS \(name)") } else { failed += 1; print("FAIL \(name) (line \(line))") }
}

let t0: Int64 = 1_796_261_400_000
let alwaysValid: (MeshEnvelope) -> Bool = { _ in true }
let neverValid: (MeshEnvelope) -> Bool = { _ in false }

func signed(_ e: MeshEnvelope) -> MeshEnvelope {
    var s = e
    s.signature = Data([0x30, 0x06, 0x02, 0x01, 0x01, 0x02, 0x01, 0x01]).base64EncodedString()
    s.originPublicKey = Data([1, 2, 3]).base64EncodedString()
    return s
}

// MARK: SHA-256 / device tag / CRC32
check(MeshSHA256.hex(Data()) == "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", "sha256 empty")
check(MeshSHA256.hex(Data("abc".utf8)) == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "sha256 abc")
check(MeshSHA256.hex(Data("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".utf8))
      == "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1", "sha256 2-block vector")
check(MeshSHA256.deviceTag("abc") == "ba7816bf8f01cfea", "device tag = first 8 bytes of sha256 (Android MeshCrypto.deviceTag)")
check(MeshCRC32.checksum(Data("123456789".utf8)) == 0xCBF43926, "crc32 check value (java.util.zip.CRC32)")
check(MeshCRC32.checksum(Data()) == 0, "crc32 empty")
check(MeshCRC32.checksum(Data("The quick brown fox jumps over the lazy dog".utf8)) == 0x414FA339, "crc32 fox")

// MARK: Envelope
let ride = MeshRideRequestPayload(vehicle: "car", pickupLat: MeshPayloadCodec.round4(36.748123),
                                  pickupLng: MeshPayloadCodec.round4(3.04219), pickupAccuracyM: 8, pickupLabel: "Hay Hydra",
                                  destinationLabel: "Grande Poste", proposedFareDzd: 850)
check(ride.pickupLat == 36.7481 && ride.pickupLng == 3.0422, "coordinates rounded to 4 decimals")
var env = MeshEnvelope.make(type: .rideRequest, requestId: "req_1", originDeviceId: "dev-1",
                            payload: MeshPayloadCodec.encode(ride), nowMs: t0, ttlSeconds: 600, maxHops: 9,
                            messageId: "m-1")
check(env.maxHops == 5, "max_hops clamped to 5")
check(env.hopCount == 0, "origin hop 0")
check(env.expiresAtUtc - env.createdAtUtc == 600_000, "ttl 600 s in ms")
let long = MeshEnvelope.make(type: .cancel, requestId: "r", originDeviceId: "d", payload: Data(), nowMs: t0, ttlSeconds: 7200)
check(long.expiresAtUtc - long.createdAtUtc == MeshValidator.maxLifetimeMs, "lifetime clamped to 30 min")
check(MeshValidator.validate(env, nowMs: t0, verify: alwaysValid) == .badSignature, "unsigned envelope rejected")
env = signed(env)
check(MeshValidator.validate(env, nowMs: t0, verify: alwaysValid) == .ok, "signed envelope valid")
check(MeshValidator.validate(env, nowMs: t0, verify: neverValid) == .badSignature, "bad signature rejected")
check(MeshValidator.validate(env, nowMs: t0 + 600_000, verify: alwaysValid) == .expired, "expired at expires_at")
check(env.secondsLeft(nowMs: t0 + 100_000) == 500, "secondsLeft 500")
check(env.secondsLeft(nowMs: t0 + 900_000) == 0, "secondsLeft clamps 0")

// Canonical input — exact Android MeshCanonical layout.
let payloadB64 = env.payload
check(String(data: env.signingInput, encoding: .utf8)
      == "BUBU_MESH_V1|1|m-1|req_1|dev-1|\(t0)|\(t0 + 600_000)|5|RIDE_REQUEST|\(payloadB64)", "canonical signing input")
var hopped = env; hopped.hopCount = 3; hopped.signature = "x"; hopped.originPublicKey = "y"
check(hopped.signingInput == env.signingInput, "hop_count / signature / key not signed")
var tampered = env; tampered.payload = Data("x".utf8).base64EncodedString()
check(tampered.signingInput != env.signingInput, "payload is signed")

let wire = try! env.jsonData()
let back = try! MeshEnvelope.decode(wire)
check(back == env, "JSON round trip")
let json = String(data: wire, encoding: .utf8)!
for key in ["protocol_version", "message_id", "request_id", "origin_device_id", "created_at_utc", "expires_at_utc",
            "hop_count", "max_hops", "message_type", "payload", "signature", "origin_public_key_spki_b64"] {
    check(json.contains("\"\(key)\""), "wire has \(key)")
}
var noKey = env; noKey.originPublicKey = nil
check(!String(data: try! noKey.jsonData(), encoding: .utf8)!.contains("origin_public_key"), "nil key omitted (Android explicitNulls=false)")
// An Android-produced envelope (kotlinx, field order differs, extra unknown field) decodes.
let androidJSON = """
{"protocol_version":1,"message_id":"0193a8f2-7c1b-7000-8a11-4f9e2b10c301","request_id":"req_offline_9941a",
"origin_device_id":"a1b2","created_at_utc":\(t0),"expires_at_utc":\(t0 + 60000),"hop_count":2,"max_hops":5,
"message_type":"DRIVER_ACK","payload":"e30=","signature":"MEUC","origin_public_key_spki_b64":"MFkw","future":1}
"""
let fromAndroid = try? MeshEnvelope.decode(Data(androidJSON.utf8))
check(fromAndroid?.messageType == .driverAck && fromAndroid?.hopCount == 2, "decodes Android envelope (unknown keys ignored)")
let ridePayloadJSON = String(data: MeshPayloadCodec.encode(ride), encoding: .utf8)!
for key in ["vehicle", "pickup_lat", "pickup_lng", "pickup_accuracy_m", "pickup_label", "destination_label",
            "proposed_fare_dzd", "payment_method"] {
    check(ridePayloadJSON.contains("\"\(key)\""), "ride payload has \(key)")
}
check(MeshPayloadCodec.decode(MeshRideRequestPayload.self, from: env) == ride, "payload round trip")
let ackJSON = #"{"request_message_id":"m-1","fare_dzd":900,"vehicle":"car","driver_ephemeral_id":"a1b2c3"}"#
check((try? JSONDecoder().decode(MeshDriverAckPayload.self, from: Data(ackJSON.utf8)))?.fareDzd == 900, "Android DRIVER_ACK payload decodes")

// Validator edge cases (Android MeshValidator parity).
var bad = env; bad.messageId = "has|pipe"
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("message_id"), "ids may not contain '|'")
bad = env; bad.hopCount = 6
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("hop_count"), "hop_count > max_hops")
bad = env; bad.protocolVersion = 2
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("protocol_version"), "version")
bad = env; bad.expiresAtUtc = bad.createdAtUtc + 31 * 60_000
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("lifetime"), "lifetime > 30 min")
bad = env; bad.createdAtUtc = t0 + 3 * 60_000; bad.expiresAtUtc = bad.createdAtUtc + 60_000
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("created_in_future"), "clock skew > 2 min")
bad = env; bad.payload = Data(repeating: 65, count: 2000).base64EncodedString()
check(MeshValidator.validate(bad, nowMs: t0, verify: alwaysValid) == .invalid("payload_size"), "payload b64 > 2048")
check(env.dupHash == MeshSHA256.hex(Data("m-1req_1".utf8)), "dup_hash = sha256(message_id + request_id)")

// MARK: Dedup LRU
var cache = MeshDedupCache(capacity: 3)
check(cache.markIfNew("a", expiresAt: t0 + 1000, nowMs: t0), "first insert new")
check(!cache.markIfNew("a", expiresAt: t0 + 1000, nowMs: t0), "duplicate rejected")
_ = cache.markIfNew("b", expiresAt: t0 + 1000, nowMs: t0)
_ = cache.markIfNew("c", expiresAt: t0 + 1000, nowMs: t0)
_ = cache.contains("a", nowMs: t0)                 // refresh a
_ = cache.markIfNew("d", expiresAt: t0 + 1000, nowMs: t0)
check(cache.count == 3, "capacity bound")
check(!cache.contains("b", nowMs: t0), "LRU evicted least-recent (b)")
check(cache.contains("a", nowMs: t0), "recently used kept (a)")
check(!cache.contains("a", nowMs: t0 + 1000), "expired id forgotten")
cache.purgeExpired(nowMs: t0 + 2000)
check(cache.count == 0, "purge expired")

// MARK: Rate limit
var limiter = MeshRateLimiter()
var allowed = 0
for i in 0..<15 where limiter.tryAcquire(peer: "p", nowMs: t0 + Int64(i) * 1000) { allowed += 1 }
check(allowed == 10, "10 packets per minute per peer")
check(limiter.tryAcquire(peer: "q", nowMs: t0), "other peer independent")
check(limiter.tryAcquire(peer: "p", nowMs: t0 + 61_000), "window slides")

// MARK: Chunking (Android wire format)
let blob = Data((0..<1000).map { UInt8($0 % 251) })
let chunks = MeshChunker.split(blob, transferId: 513, maxChunkBytes: 182)
check(chunks.count == 6, "1000 B / 169 B data = 6 chunks")
check(chunks.allSatisfy { $0.count <= 182 }, "chunks fit")
let h0 = [UInt8](chunks[0])
check(h0[0] == 0xB1 && h0[1...4] == [0, 0, 2, 1] && h0[5...6] == [0, 0] && h0[7...8] == [0, 6], "header magic/tid/index/count BE")
let crc = MeshCRC32.checksum(blob)
check(UInt32(h0[9]) << 24 | UInt32(h0[10]) << 16 | UInt32(h0[11]) << 8 | UInt32(h0[12]) == crc, "header CRC32 of whole payload")
check(MeshChunker.split(blob, transferId: 1, maxChunkBytes: 13).isEmpty, "MTU too small refused")
check(MeshChunker.split(Data(count: 16 * 1024 + 1), transferId: 1, maxChunkBytes: 200).isEmpty, "payload > 16 KB refused")
var rs = MeshReassembler()
var out: Data?
for c in chunks.reversed() { if case .complete(let d) = rs.accept(sender: "A", chunk: c, nowMs: t0) { out = d } }
check(out == blob, "reassembly out of order")
var rs2 = MeshReassembler()
check(rs2.accept(sender: "A", chunk: chunks[0], nowMs: t0) == .partial, "partial")
check(rs2.accept(sender: "A", chunk: chunks[0], nowMs: t0) == .duplicate, "duplicate chunk")
check(rs2.accept(sender: "B", chunk: chunks[1], nowMs: t0) == .partial && rs2.pendingCount == 2, "per-sender transfers")
_ = rs2.accept(sender: "C", chunk: chunks[2], nowMs: t0 + 31_000)
check(rs2.pendingCount == 1, "stale transfers expire (30 s)")
check(rs2.accept(sender: "A", chunk: Data([0xB0] + [UInt8](repeating: 0, count: 12)), nowMs: t0) == .malformed, "bad magic")
var corruptChunks = MeshChunker.split(blob, transferId: 9, maxChunkBytes: 600)
var last = [UInt8](corruptChunks[1]); last[20] ^= 0xFF; corruptChunks[1] = Data(last)
var rs3 = MeshReassembler()
var res: MeshReassembler.Result = .partial
for c in corruptChunks { res = rs3.accept(sender: "X", chunk: c, nowMs: t0) }
check(res == .corrupt && rs3.corruptCount == 1, "CRC mismatch detected")
var rs4 = MeshReassembler(timeoutMs: 30_000, maxTransfers: 2)
_ = rs4.accept(sender: "1", chunk: chunks[0], nowMs: t0)
_ = rs4.accept(sender: "2", chunk: chunks[0], nowMs: t0)
_ = rs4.accept(sender: "3", chunk: chunks[0], nowMs: t0)
check(rs4.pendingCount == 2, "max pending transfers (oldest evicted)")
let negTid = MeshChunker.split(Data("hi".utf8), transferId: -5, maxChunkBytes: 50)
var rs5 = MeshReassembler()
check(rs5.accept(sender: "n", chunk: negTid[0], nowMs: t0) == .complete(Data("hi".utf8)), "negative Int32 transfer id")

// MARK: Frames + HELLO
let frame = MeshFrame.encode(type: MeshFrame.envelope, body: wire)
let framed = MeshChunker.split(frame, transferId: 7, maxChunkBytes: 185)
var rs6 = MeshReassembler()
var got: Data?
for c in framed { if case .complete(let d) = rs6.accept(sender: "z", chunk: c, nowMs: t0) { got = d } }
check(got.map(MeshFrame.type) == MeshFrame.envelope, "frame type survives transfer")
check((try? MeshEnvelope.decode(MeshFrame.body(got ?? Data()))) == env, "envelope survives chunked frame")
let helloAndroid = #"{"v":1,"eph":"a1b2c3","dt":"0011223344556677","driver":true,"relay":true,"platform":"android"}"#
let hello = try? JSONDecoder().decode(MeshHello.self, from: Data(helloAndroid.utf8))
check(hello?.deviceTag == "0011223344556677" && hello?.driver == true && hello?.platform == "android", "Android HELLO decodes")
let helloOut = String(data: try! JSONEncoder().encode(MeshHello(eph: "abcdef", deviceTag: nil, driver: false, relay: true)), encoding: .utf8)!
check(helloOut.contains("\"eph\":\"abcdef\"") && helloOut.contains("\"platform\":\"ios\"") && !helloOut.contains("\"dt\""), "iOS HELLO encodes")
check(MeshHello.newEphemeralId().count == 6, "ephemeral id = 3 bytes hex")

// MARK: Relay policy + engine
let held = MeshHeldEnvelope(envelope: env, receivedFromPeer: "p1")
check(!MeshRelayPolicy.canForward(held, to: MeshPeer(ephemeralId: "p1", deviceTag: nil), alreadySentTo: [], nowMs: t0), "never back to sender")
check(!MeshRelayPolicy.canForward(held, to: MeshPeer(ephemeralId: "p2", deviceTag: MeshSHA256.deviceTag("dev-1")), alreadySentTo: [], nowMs: t0), "never back to origin (device tag)")
check(!MeshRelayPolicy.canForward(held, to: MeshPeer(ephemeralId: "p2", deviceTag: nil), alreadySentTo: ["p2"], nowMs: t0), "once per peer")
var atMax = held; atMax.envelope.hopCount = 5
check(!MeshRelayPolicy.canForward(atMax, to: MeshPeer(ephemeralId: "p3", deviceTag: nil), alreadySentTo: [], nowMs: t0), "no forward at hop limit")
check(!MeshRelayPolicy.canForward(held, to: MeshPeer(ephemeralId: "p3", deviceTag: nil), alreadySentTo: [], nowMs: t0 + 600_000), "no forward when expired")
check(MeshRelayPolicy.canForward(held, to: MeshPeer(ephemeralId: "p3", deviceTag: nil), alreadySentTo: [], nowMs: t0), "forward allowed")

var engine = MeshRelayEngine(ownDeviceId: "me")
check(engine.ingest(env, fromPeer: "p1", nowMs: t0, relayForOthers: false, verify: alwaysValid, isForMe: { _ in false }) == .notRelaying, "no consent = not relayed")
check(engine.ingest(env, fromPeer: "p1", nowMs: t0, relayForOthers: true, verify: alwaysValid, isForMe: { _ in false }) == .accepted(store: true, forMe: false), "consent = carried")
check(engine.ingest(env, fromPeer: "p2", nowMs: t0, relayForOthers: true, verify: alwaysValid, isForMe: { _ in false }) == .duplicate, "duplicate across peers")
var own = env; own.messageId = "m-own"; own.originDeviceId = "me"
check(engine.ingest(own, fromPeer: "p1", nowMs: t0, relayForOthers: true, verify: alwaysValid, isForMe: { _ in false }) == .ownMessage, "own message echoed back")
var forged = env; forged.messageId = "m-forged"
check(engine.ingest(forged, fromPeer: "p1", nowMs: t0, relayForOthers: true, verify: neverValid, isForMe: { _ in true }) == .rejected(.badSignature), "forged rejected")
var flood = MeshRelayEngine(ownDeviceId: "me")
var limited = 0
for i in 0..<12 {
    var e = env; e.messageId = "f\(i)"
    if flood.ingest(e, fromPeer: "spam", nowMs: t0, relayForOthers: true, verify: alwaysValid, isForMe: { _ in false }) == .rateLimited { limited += 1 }
}
check(limited == 2, "inbound flood limited to 10/min/peer")
var sos = env; sos.messageId = "sos-1"; sos.messageType = .sosAlert; sos.createdAtUtc = t0 + 5
let outgoing = engine.outgoing(for: MeshPeer(ephemeralId: "p9", deviceTag: nil),
                               candidates: [MeshHeldEnvelope(envelope: env, receivedFromPeer: "p1"),
                                            MeshHeldEnvelope(envelope: sos, receivedFromPeer: nil)], nowMs: t0)
check(outgoing.map(\.messageId) == ["sos-1", "m-1"], "SOS first")
check(outgoing.allSatisfy { $0.hopCount == 1 }, "outgoing copies carry hop_count + 1")
check(engine.outgoing(for: MeshPeer(ephemeralId: "p9", deviceTag: nil), candidates: [MeshHeldEnvelope(envelope: env, receivedFromPeer: "p1")], nowMs: t0).isEmpty, "not re-sent to same peer")
check(engine.peersSentTo("m-1") == ["p9"], "sent bookkeeping")

// MARK: State machine (Android MeshStateMachine parity)
var snap = MeshRequestSnapshot(messageId: "m-1", requestId: "req_1", messageType: .rideRequest, expiresAt: t0 + 600_000)
snap = MeshStateMachine.reduce(snap, .queued, nowMs: t0); check(snap.state == .waitingForPeers, "created -> waiting for peers")
snap = MeshStateMachine.reduce(snap, .passengerConfirmed, nowMs: t0); check(snap.state == .waitingForPeers, "cannot confirm without driver ack")
snap = MeshStateMachine.reduce(snap, .handedToPeer("p1"), nowMs: t0)
snap = MeshStateMachine.reduce(snap, .handedToPeer("p2"), nowMs: t0)
snap = MeshStateMachine.reduce(snap, .handedToPeer("p1"), nowMs: t0)
check(snap.state == .relayed && snap.relayedCount == 2, "relayed(n distinct)")
let ackPayload = MeshDriverAckPayload(requestMessageId: "m-1", fareDzd: 900, vehicle: "car", driverEphemeralId: "d1")
var ack = MeshEnvelope.make(type: .driverAck, requestId: "req_other", originDeviceId: "drv", payload: MeshPayloadCodec.encode(ackPayload), nowMs: t0)
snap = MeshStateMachine.reduce(snap, .driverAckVerified(ack), nowMs: t0); check(snap.state == .relayed, "ack for another request ignored")
ack.requestId = "req_1"
snap = MeshStateMachine.reduce(snap, .driverAckVerified(ack), nowMs: t0)
check(snap.state == .driverAckReceived && snap.ackFareDzd == 900, "driver ack received (fare from ack)")
snap = MeshStateMachine.reduce(snap, .passengerConfirmed, nowMs: t0); check(snap.state == .waitingForSync, "passenger confirm -> waiting for sync")
snap = MeshStateMachine.reduce(snap, .backendAccepted("ride-9"), nowMs: t0)
check(snap.state == .confirmedByBackend && snap.resourceId == "ride-9", "backend confirmed")
snap = MeshStateMachine.reduce(snap, .cancelled, nowMs: t0); check(snap.state == .confirmedByBackend, "terminal stays")
var exp = MeshRequestSnapshot(messageId: "x", requestId: "r", messageType: .rideRequest, expiresAt: t0 + 10)
exp = MeshStateMachine.reduce(exp, .handedToPeer("p"), nowMs: t0 + 10); check(exp.state == .expired, "any event after expiry -> expired")
var late = MeshRequestSnapshot(messageId: "x", requestId: "r", messageType: .rideRequest, expiresAt: t0 + 10, state: .waitingForSync)
late = MeshStateMachine.reduce(late, .backendAccepted(nil), nowMs: t0 + 99); check(late.state == .confirmedByBackend, "backend accept honoured after local expiry")
var sosSnap = MeshRequestSnapshot(messageId: "s", requestId: "r", messageType: .sosAlert, expiresAt: t0 + 1000)
sosSnap = MeshStateMachine.reduce(sosSnap, .driverAckVerified(ack), nowMs: t0); check(sosSnap.state == .createdLocally, "ack ignored for SOS")
check(MeshStateMachine.event(forSyncResult: "bad_signature", resourceId: nil) != nil, "sync result mapping")
check(MeshStateMachine.event(forSyncResult: "weird", resourceId: nil) == nil, "unknown result ignored")

// MARK: PIN policy
check(DeliveryPinPolicy.length(serverPinLength: nil) == 6, "default 6 digits")
check(DeliveryPinPolicy.length(serverPinLength: 4) == 4, "legacy 4 digits")
check(DeliveryPinPolicy.length(serverPinLength: 7) == 6, "unknown length -> 6")
check(DeliveryPinPolicy.sanitize("12a3 4-5678", length: 6) == "123456", "sanitize digits + cap")
check(DeliveryPinPolicy.sanitize("١٢٣", length: 6) == "", "non-ASCII digits rejected")
check(DeliveryPinPolicy.isComplete("004213", length: 6), "leading zeros complete")
check(!DeliveryPinPolicy.isComplete("4213", length: 6), "short pin incomplete")

// MARK: Offline confirmation
let ts = DeliveryConfirmationEvent.timestamp(Date(timeIntervalSince1970: TimeInterval(t0 / 1000)))
check(ts == "2026-12-03T01:30:00.000Z", "UTC ms timestamp (\(ts))")
let ev = DeliveryConfirmationEvent(eventId: "e1", orderType: .parcel, orderId: "o1", pin: "004213",
                                   confirmedAtDevice: ts, deviceId: "dev", signature: "sig")
check(String(data: ev.canonicalMessage, encoding: .utf8) == "e1|parcel|o1|004213|\(ts)", "canonical message")
let evJSON = String(data: try! JSONEncoder().encode(ev), encoding: .utf8)!
for key in ["event_id", "order_type", "order_id", "pin", "confirmed_at_device", "device_id", "signature"] {
    check(evJSON.contains("\"\(key)\""), "event wire has \(key)")
}
let tmp = URL(fileURLWithPath: NSTemporaryDirectory()).appendingPathComponent("bubu-test-\(UUID().uuidString)/q.json")
let store = PendingConfirmationStore(url: tmp)
check(store.add(ev), "queue add")
check(!store.add(ev), "no double pending confirmation for same order")
let reopened = PendingConfirmationStore(url: tmp)
check(reopened.pending.count == 1, "queue survives reopen (restart)")
reopened.markAttempt(error: "offline")
check(reopened.items[0].attempts == 1, "attempt counted")
reopened.apply(results: ["e1": "verified"])
check(reopened.status(orderType: .parcel, orderId: "o1") == .verified, "verified applied")
check(reopened.items[0].event.pin == "", "PIN wiped after final result")
check(PendingConfirmationStore(url: tmp).pending.isEmpty, "verified persisted")
check(DeliveryConfirmationStatus.duplicate.isSuccess && !DeliveryConfirmationStatus.rejectedPin.isSuccess, "status success map")
try? FileManager.default.removeItem(at: tmp.deletingLastPathComponent())

// MARK: SOS
let sosJSON = """
{"id":"s1","status":"open","channels":[{"channel":"sms_contacts","status":"not_configured","detail":"SMS_PROVIDER=log"},
{"channel":"push_contacts","status":"sent"},{"channel":"admin_queue","status":"queued"}]}
"""
let incident = try! JSONDecoder().decode(SOSIncident.self, from: Data(sosJSON.utf8))
check(incident.channels.count == 3, "sos channels decoded")
check(incident.channels[0].labelKey == "sos.status.not_configured", "not_configured never shown as sent")
let body = SOSRequestBody(latitude: 36.7, longitude: 3.0, accuracyM: 7, capturedAt: ts, rideId: nil, tripId: "t1",
                          source: .smsFallback, clientEventId: "c1")
let bodyJSON = String(data: try! JSONEncoder().encode(body), encoding: .utf8)!
check(bodyJSON.contains("\"sms_fallback\"") && bodyJSON.contains("\"client_event_id\""), "sos body wire names")
let sms = SOSMessageBuilder.smsBody(latitude: 36.75214, longitude: 3.04891, accuracyM: 7.4, capturedAt: ts,
                                    tripId: nil, template: "SOS {location} {time} {trip}")
check(sms == "SOS https://maps.apple.com/?ll=36.75214,3.04891 (±7 m) \(ts) -", "sms body (\(sms))")
check(SOSMessageBuilder.normalizedRecipient("+213 555-01 48") == "+2135550148", "recipient normalisation")
check(EmergencyContact.maxCount == 5, "max 5 contacts")
let meshSos = String(data: MeshPayloadCodec.encode(MeshSOSPayload(latitude: 36.7, longitude: 3.0, accuracyM: 7, capturedAt: t0,
                                                                   rideId: nil, clientEventId: "c1")), encoding: .utf8)!
check(meshSos.contains("\"source\":\"mesh\"") && meshSos.contains("\"captured_at\":\(t0)"), "mesh SOS payload (source mesh, epoch ms)")

// MARK: Flavor (one app, two sides)
UserDefaults.standard.removeObject(forKey: "bubu.app_side")
check(AppFlavor.current == .passenger && !AppFlavor.hasRememberedSide, "nothing remembered -> passenger side")
check(AppFlavor.passenger.accepts(serverRole: "rider") && AppFlavor.passenger.accepts(serverRole: "driver"), "the one app accepts every role")
check(AppFlavor.passenger.headerValue == "passenger" && AppFlavor.driver.headerValue == "driver", "X-Bubu-App names the side")
check(AppFlavor.sideAfterSignIn(serverRole: "rider") == .passenger, "a rider opens on the passenger side")
UserDefaults.standard.removeObject(forKey: "bubu.app_side")
check(AppFlavor.sideAfterSignIn(serverRole: "driver") == .driver && AppFlavor.current == .driver, "a driver account opens on the driver side the first time")
AppFlavor.setCurrent(.passenger)
check(AppFlavor.sideAfterSignIn(serverRole: "driver") == .passenger, "a driver account reopens on the side it last used")
check(AppFlavor.hasDriverProfile(serverRole: "driver") && !AppFlavor.hasDriverProfile(serverRole: "rider"), "only a driver role has a driver profile")
UserDefaults.standard.removeObject(forKey: "bubu.app_side")

// MARK: Backend v3 — capabilities / women-driver / consent / outbox (Models/BubuV3.swift)
let capJSON = """
{"version":3,"privacy_policy_version":"2026-12-05",
 "features":{"women_driver_option":true,"offline_sms_intake":false,"mesh_sync":true,
             "food_ordering":false,"driver_withdrawals":"request_only","bubu_ai":false,
             "bubu_assistant":true,"tester_mode":true}}
"""
let caps = try! JSONDecoder().decode(AppCapabilities.self, from: Data(capJSON.utf8))
check(caps.version == 3 && caps.privacyPolicyVersion == "2026-12-05", "capabilities version + policy version")
// Launch scope (LaunchConfig): women-driver and mesh stay hidden even when the server turns them on.
check(!caps.womenOptionAvailable && !caps.meshAvailable, "launch flags off -> hidden even when capability true")
check(caps.isAvailable(.womenDriverOption) && caps.isAvailable(.meshSync), "capability true is still parsed as available")
check(!caps.smsIntakeAvailable && !caps.foodAvailable, "capability false -> hidden")
check(caps.withdrawalsAvailable, "string 'request_only' is a real (available) feature")
check(!caps.assistantAvailable, "assistant hidden when bubu_ai=false even though bubu_assistant=true")
check(caps.testerMode, "tester_mode flag read")
check(caps.isAvailable(.goodsEstimate), "absent flag -> available (nothing hidden)")
check(AppCapabilities.allAvailable.isAvailable(.womenDriverOption), "default caps hide nothing")

check(WomenDriver.showPreferenceToggle(gender: .female, capabilityOn: true), "women toggle shown for female + capability on")
check(!WomenDriver.showPreferenceToggle(gender: .male, capabilityOn: true), "women toggle hidden for male")
check(!WomenDriver.showPreferenceToggle(gender: .female, capabilityOn: false), "women toggle hidden when capability off")
check(!WomenDriver.showPreferenceToggle(gender: nil, capabilityOn: true), "women toggle hidden when gender unknown")
check(WomenDriver.sendPreferFemale(toggleOn: true, gender: .female), "prefer_female sent for female + toggle on")
check(!WomenDriver.sendPreferFemale(toggleOn: true, gender: .male), "prefer_female never sent for non-female profile")
check(WomenDriver.isRefusal(code: "WOMEN_DRIVER_NOT_ALLOWED") && WomenDriver.isRefusal(code: "WOMEN_ONLY_REQUEST"),
      "women refusal codes recognised")
check(!WomenDriver.isRefusal(code: "RATE_LIMITED") && !WomenDriver.isRefusal(code: nil), "non-women codes not a refusal")

check(ConsentPolicy.needsConsent(acceptedVersion: nil, currentVersion: "v2"), "no stored consent -> needs consent")
check(ConsentPolicy.needsConsent(acceptedVersion: "v1", currentVersion: "v2"), "stale consent -> needs consent")
check(!ConsentPolicy.needsConsent(acceptedVersion: "v2", currentVersion: "v2"), "matching consent -> no prompt")
check(!ConsentPolicy.needsConsent(acceptedVersion: nil, currentVersion: nil), "no current version -> no prompt")
let privDoc = try! JSONDecoder().decode(LegalPrivacyDoc.self,
    from: Data(#"{"lang":"en","version":"2026-12-05","status":"DRAFT","body":"...","title":"Privacy"}"#.utf8))
check(privDoc.isDraft && privDoc.version == "2026-12-05", "privacy doc decode + draft honesty")

check(OutboxRules.isStale(.ride, ageSeconds: 601) && !OutboxRules.isStale(.ride, ageSeconds: 599), "ride stale after 10 min")
check(!OutboxRules.isStale(.goods, ageSeconds: 601) && OutboxRules.isStale(.parcel, ageSeconds: 3601), "delivery stale after 60 min")
check(OutboxRules.shouldReplay(httpStatus: nil) && OutboxRules.shouldReplay(httpStatus: 503), "replay on transport error / 5xx")
check(!OutboxRules.shouldReplay(httpStatus: 403) && !OutboxRules.shouldReplay(httpStatus: 400), "never replay a 4xx-refused create")
check(OutboxRules.isValid(clientEventId: OutboxRules.newClientEventId()), "generated client_event_id is 8-64 chars")
check(!OutboxRules.isValid(clientEventId: "short"), "too-short client_event_id rejected")

runAITests()
runCommissionTests()
runDriverPagesTests()

print("\nRESULT: \(passed) passed, \(failed) failed")
exit(failed == 0 ? 0 : 1)
