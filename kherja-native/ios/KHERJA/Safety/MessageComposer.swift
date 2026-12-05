import MessageUI
import SwiftUI
import UIKit

/// SMS fallback composer (MFMessageComposeViewController). iOS NEVER sends an SMS silently: the sheet opens
/// pre-filled and the user must tap Send. The SOS screen says so before opening it. NOT VERIFIED (needs a device;
/// the Simulator cannot send texts, `canSendText` is false there).
struct MessageComposer: UIViewControllerRepresentable {
    enum Outcome { case sent, cancelled, failed }

    static var canSendText: Bool { MFMessageComposeViewController.canSendText() }

    let recipients: [String]
    let body: String
    let onFinish: (Outcome) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onFinish: onFinish) }

    func makeUIViewController(context: Context) -> MFMessageComposeViewController {
        let vc = MFMessageComposeViewController()
        vc.recipients = recipients
        vc.body = body
        vc.messageComposeDelegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ uiViewController: MFMessageComposeViewController, context: Context) {}

    final class Coordinator: NSObject, MFMessageComposeViewControllerDelegate {
        let onFinish: (Outcome) -> Void
        init(onFinish: @escaping (Outcome) -> Void) { self.onFinish = onFinish }

        func messageComposeViewController(_ controller: MFMessageComposeViewController,
                                          didFinishWith result: MessageComposeResult) {
            let outcome: Outcome
            switch result {
            case .sent: outcome = .sent
            case .cancelled: outcome = .cancelled
            default: outcome = .failed
            }
            controller.dismiss(animated: true) { self.onFinish(outcome) }
        }
    }
}
