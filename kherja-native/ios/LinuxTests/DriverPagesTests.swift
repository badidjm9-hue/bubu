import Foundation

// Driver pages V3 pure-logic tests: counter suggestions, rides-left plural keys, wallet JSON decoding, wallet blocked decoding,
// top-up rules and failures, ledger grouping, vehicle wizard flow / data / review, access status, profile rules, photo scaling,
// and every runtime localization key present in the catalog with en / ar / fr. Counters come from main.swift. Linux only.

private func chk(_ cond: @autoclosure () -> Bool, _ name: String, line: Int = #line) {
    if cond() { passed += 1; print("PASS \(name)") } else { failed += 1; print("FAIL \(name) (line \(line))") }
}
private func dec<T: Decodable>(_ t: T.Type, _ json: String) -> T? { try? JSONDecoder().decode(T.self, from: Data(json.utf8)) }

func runDriverPagesTests() {
    // MARK: counter suggestions (+5 %, +10 %, +15 %, nearest 5 DA, capped at 3x)
    chk(CounterSuggestions.forFare(300) == [315, 330, 345], "300 DA -> 315 / 330 / 345")
    chk(CounterSuggestions.forFare(500) == [525, 550, 575], "500 DA -> 525 / 550 / 575")
    chk(CounterSuggestions.forFare(850) == [895, 935, 980], "850 DA -> 895 / 935 / 980 (rounded to 5)")
    chk(CounterSuggestions.forFare(333) == [350, 365, 385], "333 DA -> 350 / 365 / 385")
    chk(CounterSuggestions.of(proposed: 302.5) == [320, 335, 350], "fractional proposal still gives three rounded prices")
    chk(CounterSuggestions.of(proposed: 850, maxDZD: 850 * 3).count == 3, "cap of 3x leaves a normal fare untouched")
    chk(CounterSuggestions.forFare(0).isEmpty && CounterSuggestions.forFare(-10).isEmpty, "no suggestion for a zero or negative price")
    chk(CounterSuggestions.forFare(10).isEmpty, "10 DA -> nothing is above the proposal after rounding to 5")
    chk(CounterSuggestions.forFare(20) == [25], "20 DA -> only 25 (21 and 22 round back to 20)")
    chk(CounterSuggestions.of(proposed: 100, maxDZD: 110) == [105, 110], "capped at the maximum, duplicates removed")
    chk(CounterSuggestions.of(proposed: 100, maxDZD: 100).isEmpty, "cap equal to the proposal leaves nothing above it")
    chk(CounterSuggestions.forFare(1000).allSatisfy { $0 % 5 == 0 && $0 > 1000 && $0 <= 3000 }, "all multiples of 5, above and within 3x")
    chk(CounterSuggestions.of(proposed: 1000).count == 3, "three distinct suggestions for a normal fare")

    // MARK: rides left (plural keys per language)
    chk(WalletRides.key("dp.rides_left", n: 0, lang: "ar") == "dp.rides_left.zero", "ar 0 -> zero")
    chk(WalletRides.key("dp.rides_left", n: 1, lang: "ar") == "dp.rides_left.one", "ar 1 -> one")
    chk(WalletRides.category(2, lang: "ar") == "two", "ar 2 -> two")
    chk(WalletRides.category(3, lang: "ar") == "few" && WalletRides.category(10, lang: "ar") == "few", "ar 3..10 -> few")
    chk(WalletRides.category(11, lang: "ar") == "many" && WalletRides.category(99, lang: "ar") == "many", "ar 11..99 -> many")
    chk(WalletRides.category(100, lang: "ar") == "other" && WalletRides.category(102, lang: "ar") == "other", "ar 100 and 102 -> other")
    chk(WalletRides.category(0, lang: "fr") == "one" && WalletRides.category(1, lang: "fr") == "one", "fr 0 and 1 -> one")
    chk(WalletRides.category(2, lang: "fr") == "other" && WalletRides.category(19, lang: "fr") == "other", "fr 2+ -> other")
    chk(WalletRides.category(1, lang: "en") == "one" && WalletRides.category(0, lang: "en") == "other"
        && WalletRides.category(19, lang: "en") == "other", "en 1 -> one, others -> other")
    chk(WalletRides.category(-3, lang: "en") == "other", "negative count never crashes")
    chk(WalletRides.allKeys.count == 12, "12 rides plural keys (6 categories x 2 bases)")

    // MARK: wallet JSON (CONTRACTS_V2 section 8 examples)
    let sum = dec(WalletSummary.self, #"{"balance_dzd":593.75,"rides_left":19,"blocked":false,"blocked_reason":null,"pending_topup_dzd":0}"#)
    chk(sum?.balanceDZD == 593.75 && sum?.ridesLeft == 19 && sum?.blocked == false && sum?.blockedReason == nil, "wallet summary decodes")
    let low = dec(WalletSummary.self, #"{"balance_dzd":12.5,"rides_left":0,"blocked":true,"blocked_reason":"wallet_low","pending_topup_dzd":625}"#)
    chk(low?.blocked == true && low?.blockedReason == "wallet_low" && low?.pendingTopupDZD == 625, "wallet summary blocked + pending top-up")
    let odd = dec(WalletSummary.self, #"{"balance_dzd":"40","rides_left":1.0}"#)
    chk(odd?.balanceDZD == 40 && odd?.ridesLeft == 1, "wallet summary tolerates strings and doubles")
    let empty = dec(WalletSummary.self, "{}")
    chk(empty == WalletSummary(), "wallet summary decodes an empty object to zeros")

    let ledgerJSON = #"{"data":[{"id":"a","kind":"ride_fee","amount_dzd":-31.25,"created_at":"2026-12-14T09:00:00.000Z","label_key":"wallet.ride_fee"},{"id":"b","kind":"topup","amount_dzd":625,"created_at":"2026-12-15T10:00:00.000Z","label_key":"wallet.topup"},{"id":"c","kind":"adjustment","amount_dzd":-50,"created_at":"2026-12-15T08:00:00.000Z"},{"broken":true}],"next_cursor":"abc"}"#
    let page = dec(WalletLedgerPage.self, ledgerJSON)
    chk(page?.lines.count == 4 && page?.nextCursor == "abc", "ledger page decodes (a bad row degrades, it does not drop the page)")
    chk(dec(WalletLedgerPage.self, #"{"data":[],"next_cursor":null}"#)?.nextCursor == nil, "null next_cursor -> nil")
    chk(dec(WalletLedgerPage.self, #"[{"id":"x","kind":"refund","amount_dzd":10}]"#)?.lines.count == 1, "bare array ledger accepted")
    let groups = WalletLedgerLogic.grouped(page?.lines ?? [])
    chk(groups.count == 3 && groups[0].day == "2026-12-15" && groups[0].lines.count == 2 && groups[0].lines[0].id == "b", "ledger grouped by day, newest first")
    chk(groups[1].day == "2026-12-14" && groups[2].day == "", "ledger keeps an undated section last")
    chk(WalletLedgerLogic.shortDate("2026-12-15T10:00:00.000Z") == "15/12/2026", "short date dd/MM/yyyy")
    chk(WalletLedgerLogic.shortDate(nil) == "" && WalletLedgerLogic.shortDate("garbage-text") == "", "short date unreadable -> empty")
    chk(page?.lines.first(where: { $0.id == "a" })?.titleKey == "dp.tx_ride_fee", "ride_fee row label key")
    chk(WalletLedgerLine(id: "z", kind: "weird", amountDZD: 1, createdAt: nil).titleKey == "dp.tx_other", "unknown kind -> generic label")

    let pk = dec(WalletPackages.self, #"{"data":[{"id":"pack_20","price_dzd":625,"rides":20},{"id":"pack_40","price_dzd":1250,"rides":40},{"id":"bad","price_dzd":0,"rides":3}],"custom_amount":{"min_dzd":150,"max_dzd":50000}}"#)
    chk(pk?.packages.count == 2 && pk?.packages.first?.rides == 20 && pk?.packages.first?.amountDZD == 625, "packages decode, invalid ones dropped")
    chk(pk?.minCustomDZD == 150 && pk?.maxCustomDZD == 50000, "custom amount range from the server")
    chk(dec(WalletPackages.self, "[]")?.minCustomDZD == 100, "default custom minimum 100")

    let ins = dec(WalletInstructions.self, #"{"methods":[{"method":"baridimob","enabled":true,"rip":"00799999000123456789","holder":"BUBU SPA","copy_value":"00799999000123456789","requires_proof":true},{"method":"flexy","enabled":false,"number":"0550000000"},{"method":"chargily","enabled":true}],"steps":["wallet.step.pay_outside_app","wallet.step.unknown_new","Plain sentence"],"min_amount_dzd":100,"max_amount_dzd":100000}"#)
    chk(ins?.methods.count == 3 && ins?.usable.count == 1 && ins?.usable.first?.method == "baridimob", "only enabled baridimob / flexy are usable")
    chk(ins?.usable.first?.account == "00799999000123456789" && ins?.usable.first?.toCopy == "00799999000123456789", "account and copy value")
    chk(WalletSteps.resolve("wallet.step.pay_outside_app") == .key("dp.wstep.pay_outside_app"), "known step key -> local key")
    chk(WalletSteps.resolve("wallet.step.unknown_new") == .skip, "unknown step key never shown raw")
    chk(WalletSteps.resolve("Plain sentence") == .text("Plain sentence") && WalletSteps.resolve("  ") == .skip, "free text kept, blank skipped")

    let tp = dec(WalletTopup.self, #"{"id":"t1","method":"baridimob","amount_dzd":625,"package_id":"pack_20","reference":"REC-1","status":"pending","needs_info_question":null,"rejection_code":null,"rejection_reason":null,"has_proof":true,"created_at":"2026-12-15T10:00:00Z","updated_at":"x","reviewed_at":null}"#)
    chk(tp?.amountDZD == 625 && tp?.status == "pending" && tp?.hasProof == true && tp?.statusKey == "dp.st_pending", "top-up decodes")
    chk(dec(WalletTopup.self, #"{"status":"needs_info"}"#)?.statusKey == "dp.st_needs_info", "needs_info status key")
    chk(dec(WalletTopup.self, #"{"status":"brand_new"}"#)?.statusKey == "dp.st_other", "unknown status -> generic")
    chk(dec(WalletTopupList.self, #"{"data":[{"id":"1","status":"approved"},{"id":"2","status":"rejected"}],"page":1}"#)?.topups.count == 2, "top-up list decodes")

    // MARK: top-up rules
    let p20 = WalletPackage(id: "pack_20", priceDZD: 625, rides: 20)
    chk(WalletTopupRules.amount(package: p20, custom: "9999") == 625, "package fixes the amount")
    chk(WalletTopupRules.amount(package: nil, custom: "300") == 300, "custom amount")
    chk(WalletTopupRules.amount(package: nil, custom: "99") == nil, "below the minimum")
    chk(WalletTopupRules.amount(package: nil, custom: "100001") == nil, "above the maximum")
    chk(WalletTopupRules.amount(package: nil, custom: "\u{0663}\u{0660}\u{0660}") == 300, "Arabic-Indic digits accepted")
    chk(WalletTopupRules.amount(package: nil, custom: "1 250") == 1250, "space separator ignored")
    chk(WalletTopupRules.amount(package: nil, custom: "") == nil, "empty custom -> nil")
    chk(WalletTopupRules.amount(package: nil, custom: "150", min: 200, max: 500) == nil, "server range respected")
    chk(WalletTopupRules.canSubmit(amount: 625, method: "baridimob", hasProof: true, reference: "REC-123"), "can submit when complete")
    chk(!WalletTopupRules.canSubmit(amount: nil, method: "baridimob", hasProof: true, reference: "REC-123"), "no amount -> cannot submit")
    chk(!WalletTopupRules.canSubmit(amount: 625, method: nil, hasProof: true, reference: "REC-123"), "no method -> cannot submit")
    chk(!WalletTopupRules.canSubmit(amount: 625, method: "flexy", hasProof: false, reference: "REC-123"), "no proof -> cannot submit")
    chk(!WalletTopupRules.canSubmit(amount: 625, method: "flexy", hasProof: true, reference: ""), "no reference -> cannot submit")
    chk(!WalletTopupRules.canSubmit(amount: 625, method: "flexy", hasProof: true, reference: "ab"), "reference too short -> cannot submit")

    chk(WalletTopupFailure.messageKey(status: 409, code: "CONFLICT", reason: "duplicate_reference") == "driver.commission.err.duplicate_reference", "duplicate reference reuses the commission message")
    chk(WalletTopupFailure.messageKey(status: 409, code: "CONFLICT", reason: "method_unavailable") == "dp.err.method_unavailable", "method_unavailable has its own message")
    chk(WalletTopupFailure.messageKey(status: 400, code: "VALIDATION_ERROR", reason: "amount_mismatch") == "dp.err.amount_mismatch", "amount_mismatch")
    chk(WalletTopupFailure.messageKey(status: 400, code: nil, reason: "bad_package") == "dp.err.bad_package", "bad_package")
    chk(WalletTopupFailure.messageKey(status: 409, code: nil, reason: "too_many_pending") == "dp.err.too_many_pending", "too_many_pending has a wallet message (not the weekly one)")
    chk(WalletTopupFailure.messageKey(status: 429, code: "RATE_LIMITED", reason: nil) == "driver.commission.err.rate_limited", "429 -> rate limited")
    chk(WalletTopupFailure.messageKey(status: 0, code: nil, reason: nil) == "driver.commission.err.offline", "status 0 -> offline")

    // MARK: wallet blocked (403 COMMISSION_OVERDUE, details.reason wallet_low)
    let body403 = #"{"code":"COMMISSION_OVERDUE","message":"Your balance is too low to go online.","details":{"reason":"wallet_low","overdue_dzd":0,"oldest_due_date":null,"balance_dzd":12.5,"rides_left":0},"request_id":"r1"}"#
    let blk = WalletBlock.decode(body: Data(body403.utf8))
    chk(blk == WalletBlock(reason: "wallet_low", balanceDZD: 12.5, ridesLeft: 0), "blocked body decodes: reason, balance, rides left")
    chk(WalletBlock.decode(body: Data(#"{"code":"RATE_LIMITED","message":"x"}"#.utf8)) == nil, "another error code is not a wallet block")
    chk(WalletBlock.decode(body: Data("not json".utf8)) == nil, "garbage body is not a wallet block")
    chk(WalletBlock.decode(body: Data(#"{"code":"COMMISSION_OVERDUE"}"#.utf8))?.reason == "wallet_low", "block without details defaults to wallet_low")
    chk(WalletBlock.isWalletBlock(code: "COMMISSION_OVERDUE", status: 403), "403 COMMISSION_OVERDUE is the block")
    chk(!WalletBlock.isWalletBlock(code: "COMMISSION_OVERDUE", status: 409) && !WalletBlock.isWalletBlock(code: "FORBIDDEN", status: 403), "other 403 / other status is not the block")
    let reqPage = dec(DriverRequestsPageProbe.self, #"{"data":[],"commission_blocked":true,"blocked_reason":"wallet_low"}"#)
    chk(reqPage?.commissionBlocked == true && reqPage?.blockedReason == "wallet_low", "GET /drivers/requests blocked flag + reason")

    // MARK: wizard flow
    chk(VehicleWizardData.next(.vehicle, moto: true) == .capacity && VehicleWizardData.next(.vehicle, moto: false) == .cert, "capacity page only for motorcycles")
    chk(VehicleWizardData.next(.capacity, moto: true) == .cert && VehicleWizardData.next(.cert, moto: false) == .info, "cert -> info")
    chk(VehicleWizardData.next(.info, moto: false) == .vehiclePhoto && VehicleWizardData.next(.vehiclePhoto, moto: false) == .certPhoto, "info -> photos")
    chk(VehicleWizardData.next(.certPhoto, moto: false) == .criminal && VehicleWizardData.next(.criminal, moto: false) == .review, "cert photo -> criminal -> review")
    chk(VehicleWizardData.next(.review, moto: false) == .status && VehicleWizardData.next(.status, moto: false) == .status, "review -> status, status stays")
    chk(VehicleWizardData.previous(.cert, moto: true) == .capacity && VehicleWizardData.previous(.cert, moto: false) == .vehicle, "back from cert depends on the vehicle")
    chk(VehicleWizardData.previous(.vehiclePhoto, moto: false) == nil, "no back from the first photo page (the vehicle is already registered)")
    chk(VehicleWizardData.previous(.certPhoto, moto: false) == .vehiclePhoto && VehicleWizardData.previous(.review, moto: true) == .criminal, "photo pages chain back")
    chk(VehicleWizardData.previous(.vehicle, moto: false) == nil && VehicleWizardData.previous(.status, moto: false) == nil, "first and last pages have no previous")
    chk(VehicleWizardData.stepOf(.vehicle)?.n == 1 && VehicleWizardData.stepOf(.info)?.n == 2 && VehicleWizardData.stepOf(.criminal)?.n == 3
        && VehicleWizardData.stepOf(.review) == nil && VehicleWizardData.stepOf(.vehicle)?.of == 3, "progress bar parts 1 / 2 / 3, none on review and status")
    var ws = WizardState()
    ws.setMoto(true); ws.next()
    chk(ws.page == .capacity, "state: moto goes through capacity")
    ws.brand = "Yamaha"; ws.setMoto(false)
    chk(ws.brand == "" && ws.capacity == nil && ws.moto == false, "switching vehicle clears the brand and the capacity")
    ws.setMoto(false); ws.brand = "Kia"
    chk(ws.brand == "Kia", "choosing the same vehicle again keeps the brand")
    ws.setYear("20a18x99"); chk(ws.year == "2018", "year keeps 4 digits only")
    ws.setYear("\u{0662}\u{0660}\u{0662}\u{0660}"); chk(ws.year == "2020", "Arabic-Indic year digits normalised")
    ws.page = .cert
    chk(ws.back() && ws.page == .vehicle, "state: back works")
    ws.page = .vehiclePhoto
    chk(!ws.back() && ws.page == .vehiclePhoto, "state: back from the first photo page is refused")
    ws.showErrors = true; ws.go(.info)
    chk(!ws.showErrors, "going to a page clears the validation errors")

    // MARK: wizard data
    let y = 2026
    chk(VehicleWizardData.yearOk("2018", currentYear: y) && VehicleWizardData.yearOk("2027", currentYear: y) && VehicleWizardData.yearOk("1980", currentYear: y), "valid years")
    chk(!VehicleWizardData.yearOk("1979", currentYear: y) && !VehicleWizardData.yearOk("2028", currentYear: y) && !VehicleWizardData.yearOk("201", currentYear: y)
        && !VehicleWizardData.yearOk("20x8", currentYear: y) && !VehicleWizardData.yearOk("", currentYear: y), "invalid years")
    chk(VehicleWizardData.plateOk("12345 112 16") && VehicleWizardData.plateOk(" AB12 ") && !VehicleWizardData.plateOk("123") && !VehicleWizardData.plateOk("   "), "plate needs 4 characters")
    chk(VehicleWizardData.infoValid(brand: "Kia", model: "Rio", colourId: "red", year: "2019", plate: "12345 112 16", currentYear: y), "info valid")
    chk(!VehicleWizardData.infoValid(brand: "", model: "Rio", colourId: "red", year: "2019", plate: "12345", currentYear: y)
        && !VehicleWizardData.infoValid(brand: "Kia", model: " ", colourId: "red", year: "2019", plate: "12345", currentYear: y)
        && !VehicleWizardData.infoValid(brand: "Kia", model: "Rio", colourId: nil, year: "2019", plate: "12345", currentYear: y)
        && !VehicleWizardData.infoValid(brand: "Kia", model: "Rio", colourId: "nope", year: "2019", plate: "12345", currentYear: y)
        && !VehicleWizardData.infoValid(brand: "Kia", model: "Rio", colourId: "red", year: "19", plate: "12345", currentYear: y)
        && !VehicleWizardData.infoValid(brand: "Kia", model: "Rio", colourId: "red", year: "2019", plate: "12", currentYear: y), "info invalid cases")
    chk(VehicleWizardData.colours.count == 16 && Set(VehicleWizardData.colours.map { $0.id }).count == 16, "16 distinct colours")
    chk(VehicleWizardData.colour(id: "violet")?.swatchHex == 0x7B3FE4 && VehicleWizardData.colour(id: nil) == nil, "colour lookup")
    let carGroups = VehicleWizardData.grouped(VehicleWizardData.carBrands, query: "")
    chk(carGroups.first?.letter == "B" || carGroups.first?.letter == "A", "brand groups start at A or B")
    chk(carGroups.map { $0.letter } == carGroups.map { $0.letter }.sorted(), "letter headers in order")
    chk(carGroups.first(where: { $0.letter == "C" })?.names.contains("Citro\u{00EB}n") == true, "accented brand grouped under its plain letter (Citroen -> C)")
    chk(carGroups.first(where: { $0.letter == "S" })?.names.contains("\u{0160}koda") == true, "Skoda grouped under S")
    chk(carGroups.flatMap { $0.names }.count == VehicleWizardData.carBrands.count, "grouping drops nothing")
    chk(VehicleWizardData.grouped(VehicleWizardData.carBrands, query: "citroen").flatMap { $0.names } == ["Citro\u{00EB}n"], "search is accent-insensitive")
    chk(VehicleWizardData.grouped(VehicleWizardData.carBrands, query: "KIA").flatMap { $0.names } == ["Kia"], "search is case-insensitive")
    chk(VehicleWizardData.grouped(VehicleWizardData.carBrands, query: "zzz").isEmpty, "no match -> no group")
    chk(VehicleWizardData.grouped(["alpha", "Beta", "9lives"], query: "").map { $0.letter } == ["#", "A", "B"], "digit-led names get a # header")
    chk(VehicleWizardData.brands(moto: true).contains("Yamaha") && !VehicleWizardData.brands(moto: false).contains("Yamaha"), "brand list per vehicle")

    // MARK: review rows
    let allDocs: [String: (status: String, reason: String?)] = [
        "national_id": ("approved", nil), "driving_licence": ("pending", nil), "vehicle_registration": ("pending", nil), "insurance": ("pending", nil),
    ]
    let okRows = WizardReview.rows(infoOk: true, vehiclePhoto: true, criminalPhoto: false, docs: allDocs, moto: false)
    chk(WizardReview.sendEnabled(okRows), "send enabled when every required row is ok (criminal record is optional)")
    chk(okRows.last?.key == "criminal" && okRows.last?.status == .notRequired && okRows.last?.required == false, "criminal record row is optional")
    chk(okRows.count == 7, "car: info, photo, 4 documents, criminal record")
    let motoRows = WizardReview.rows(infoOk: true, vehiclePhoto: true, criminalPhoto: true, docs: allDocs, moto: true)
    chk(motoRows.count == 6 && !motoRows.contains(where: { $0.key == "insurance" }), "moto does not require insurance")
    let missingRows = WizardReview.rows(infoOk: true, vehiclePhoto: false, criminalPhoto: false, docs: allDocs, moto: false)
    chk(!WizardReview.sendEnabled(missingRows) && missingRows.first(where: { $0.key == "vphoto" })?.status == .missing, "missing vehicle photo blocks sending")
    var rejectedDocs = allDocs
    rejectedDocs["driving_licence"] = ("rejected", "Photo unreadable")
    let rejRows = WizardReview.rows(infoOk: true, vehiclePhoto: true, criminalPhoto: false, docs: rejectedDocs, moto: false)
    chk(!WizardReview.sendEnabled(rejRows) && rejRows.first(where: { $0.key == "driving_licence" })?.status == .fix
        && rejRows.first(where: { $0.key == "driving_licence" })?.detail == "Photo unreadable", "rejected document -> fix, with the reason")
    chk(WizardReview.rows(infoOk: false, vehiclePhoto: true, criminalPhoto: false, docs: allDocs, moto: false).first?.status == .fix, "info not valid -> fix")
    var noCert = allDocs
    noCert["vehicle_registration"] = nil
    let noCertRows = WizardReview.rows(infoOk: true, vehiclePhoto: true, criminalPhoto: false, docs: noCert, moto: false)
    chk(noCertRows.first(where: { $0.key == "vehicle_registration" })?.status == .missing && noCertRows.first(where: { $0.key == "vehicle_registration" })?.page == .certPhoto,
        "missing certificate sends the driver to the certificate photo page")
    chk(noCertRows.first(where: { $0.key == "national_id" })?.page == nil, "other documents go to the documents hub (no wizard page)")

    // MARK: photo scaling (long edge 1600 px)
    let big = PhotoScale.fit(width: 4032, height: 3024)
    chk(big.width == 1600 && big.height == 1200, "4032x3024 -> 1600x1200")
    let tall = PhotoScale.fit(width: 3024, height: 4032)
    chk(tall.width == 1200 && tall.height == 1600, "portrait keeps the ratio")
    chk(PhotoScale.fit(width: 800, height: 600) == (800, 600), "small photos are never enlarged")
    chk(PhotoScale.fit(width: 1600, height: 1600) == (1600, 1600), "exactly 1600 stays")
    chk(PhotoScale.fit(width: 0, height: 100) == (0, 0), "empty size -> zero")

    // MARK: access status
    chk(AccessLogic.notificationsOn(authorizationRaw: 2) && AccessLogic.notificationsOn(authorizationRaw: 3), "notifications on when authorized / provisional")
    chk(!AccessLogic.notificationsOn(authorizationRaw: 0) && !AccessLogic.notificationsOn(authorizationRaw: 1), "notifications off when undetermined / denied")
    chk(AccessLogic.locationOn(authorizationRaw: 4) && AccessLogic.locationOn(authorizationRaw: 3), "location on for while-in-use (and always)")
    chk(!AccessLogic.locationOn(authorizationRaw: 0) && !AccessLogic.locationOn(authorizationRaw: 1) && !AccessLogic.locationOn(authorizationRaw: 2), "location off when undetermined / restricted / denied")
    chk(AccessLogic.canAsk(item: .location, authorizationRaw: 0) && !AccessLogic.canAsk(item: .location, authorizationRaw: 2), "ask only while undetermined")
    chk(AccessLogic.needsSettings(item: .notifications, authorizationRaw: 1) && AccessLogic.needsSettings(item: .location, authorizationRaw: 2)
        && AccessLogic.needsSettings(item: .location, authorizationRaw: 1) && !AccessLogic.needsSettings(item: .location, authorizationRaw: 0), "denied -> open Settings")
    chk(AccessStatusValues(notifications: true, location: true).allDone && !AccessStatusValues(notifications: true, location: false).allDone, "all done needs both")
    chk(AccessStatusValues(notifications: true, location: false).done(.notifications) && !AccessStatusValues(notifications: true, location: false).done(.location), "per-item tick")

    // MARK: profile rules
    chk(ProfileLogic.split("Ahmed Ben Ali").first == "Ahmed" && ProfileLogic.split("Ahmed Ben Ali").last == "Ben Ali", "split: first word / the rest")
    chk(ProfileLogic.split("  Samira  ").first == "Samira" && ProfileLogic.split("  Samira  ").last == "", "split: single name")
    chk(ProfileLogic.split("").first == "" && ProfileLogic.split("").last == "", "split: empty")
    chk(ProfileLogic.join(first: " Ahmed ", last: "Ben Ali") == "Ahmed Ben Ali" && ProfileLogic.join(first: "Ahmed", last: "") == "Ahmed", "join")
    chk(ProfileLogic.mask("0550123451") == "05\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}51", "phone masked: first two and last two digits")
    chk(ProfileLogic.mask("+213550123451") == "+2\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}51", "long phone: at most 8 dots")
    chk(ProfileLogic.mask("1234") == "1234" && ProfileLogic.mask("") == "", "short phone left as is")
    chk(ProfileLogic.emailOk("") && ProfileLogic.emailOk("a@b.dz") && ProfileLogic.emailOk(" a.b@c.co.dz "), "valid or empty e-mail")
    chk(!ProfileLogic.emailOk("a@b") && !ProfileLogic.emailOk("a b@c.dz") && !ProfileLogic.emailOk("@b.dz") && !ProfileLogic.emailOk("a@@b.dz") && !ProfileLogic.emailOk("a@b."), "invalid e-mail")
    chk(ProfileLogic.canSave(first: "Ahmed", email: "") && !ProfileLogic.canSave(first: " ", email: "") && !ProfileLogic.canSave(first: "A", email: "bad"), "save needs a first name and a valid e-mail")
    chk(ProfileLogic.nameToSend(verified: true, first: "X", last: "Y", current: "Old") == nil, "verified account never sends the name")
    chk(ProfileLogic.nameToSend(verified: false, first: "Ahmed", last: "Ben", current: "Ahmed Ben") == nil, "unchanged name not sent")
    chk(ProfileLogic.nameToSend(verified: false, first: "Ahmed", last: "Ben Ali", current: "Ahmed Ben") == "Ahmed Ben Ali", "changed name sent")
    chk(ProfileLogic.nameToSend(verified: false, first: " ", last: "", current: "Ahmed") == nil, "empty name never sent")

    // MARK: every runtime localization key exists with en / ar / fr
    let catalog = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
        .appendingPathComponent("KHERJA/Localizable.xcstrings")
    if let data = try? Data(contentsOf: catalog),
       let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
       let strings = root["strings"] as? [String: Any] {
        var missing: [String] = []
        for key in DriverPagesStrings.dynamicKeys {
            let loc = ((strings[key] as? [String: Any])?["localizations"] as? [String: Any]) ?? [:]
            for lang in ["en", "ar", "fr"] {
                let value = ((loc[lang] as? [String: Any])?["stringUnit"] as? [String: Any])?["value"] as? String
                if (value ?? "").isEmpty { missing.append("\(key)/\(lang)") }
            }
        }
        if !missing.isEmpty { print("MISSING: \(missing)") }
        chk(missing.isEmpty, "all \(DriverPagesStrings.dynamicKeys.count) dynamic driver-pages keys have en/ar/fr")
        // The per-ride fee amount is written nowhere in the wallet strings (en / fr / ar), and no digit pairs like 31.25 / 31,25 appear.
        var leaks: [String] = []
        for (key, value) in strings where key.hasPrefix("dp.") {
            let loc = ((value as? [String: Any])?["localizations"] as? [String: Any]) ?? [:]
            for lang in ["en", "ar", "fr"] {
                let text = ((loc[lang] as? [String: Any])?["stringUnit"] as? [String: Any])?["value"] as? String ?? ""
                if text.contains("31.25") || text.contains("31,25") || text.contains("31\u{066B}25") { leaks.append("\(key)/\(lang)") }
            }
        }
        chk(leaks.isEmpty, "no dp.* string contains the flat per-ride fee")
        // Every dp.* key has all three languages (a half-translated key would show the key itself).
        var partial: [String] = []
        for (key, value) in strings where key.hasPrefix("dp.") {
            let loc = ((value as? [String: Any])?["localizations"] as? [String: Any]) ?? [:]
            for lang in ["en", "ar", "fr"] {
                let text = ((loc[lang] as? [String: Any])?["stringUnit"] as? [String: Any])?["value"] as? String ?? ""
                if text.isEmpty { partial.append("\(key)/\(lang)") }
            }
        }
        chk(partial.isEmpty, "every dp.* key has en/ar/fr (\(strings.keys.filter { $0.hasPrefix("dp.") }.count) keys)")
    } else {
        chk(false, "Localizable.xcstrings readable from LinuxTests")
    }
}

/// Stand-in for the `commission_blocked` / `blocked_reason` part of the queue page (the real decoder, DriverRequestsPage, is not pure).
private struct DriverRequestsPageProbe: Decodable {
    var commissionBlocked: Bool
    var blockedReason: String?
    enum CodingKeys: String, CodingKey { case commissionBlocked = "commission_blocked", blockedReason = "blocked_reason" }
}
