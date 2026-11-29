import AVFoundation
import SwiftUI
import UIKit

/// Plays one bundled splash video, muted, aspect-fill, with no controls.
/// The player layer fills the whole screen edge-to-edge
/// (`.resizeAspectFill`); the hosting view applies `.ignoresSafeArea()`,
/// so no padding, bars or background show around the video.
/// Calls `onEnded` when the video finishes naturally **or** after
/// `maxSeconds` of playback, whichever comes first — a safety net so the
/// intro can never overrun even if the player misbehaves.
struct SplashVideoPlayer: UIViewRepresentable {
    let url: URL
    let maxSeconds: TimeInterval
    let onEnded: () -> Void

    func makeUIView(context: Context) -> SplashPlayerView {
        let view = SplashPlayerView()
        view.configure(url: url, maxSeconds: maxSeconds, onEnded: onEnded)
        return view
    }

    func updateUIView(_ uiView: SplashPlayerView, context: Context) {}

    static func dismantleUIView(_ uiView: SplashPlayerView, coordinator: ()) {
        uiView.teardown()
    }
}

final class SplashPlayerView: UIView {
    override static var layerClass: AnyClass { AVPlayerLayer.self }

    private var player: AVPlayer?
    private var endObserver: NSObjectProtocol?
    private var timeObserver: Any?
    private var onEnded: (() -> Void)?
    private var didEnd = false

    func configure(url: URL, maxSeconds: TimeInterval, onEnded: @escaping () -> Void) {
        self.onEnded = onEnded
        let player = AVPlayer(url: url)
        player.isMuted = true // the videos' own audio is muted; the
        // motorcycle engine sound + horn (MotoEngineSound) is the intro audio.
        player.actionAtItemEnd = .pause
        self.player = player
        if let layer = layer as? AVPlayerLayer {
            layer.player = player
            layer.videoGravity = .resizeAspectFill
        }
        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: player.currentItem,
            queue: .main
        ) { [weak self] _ in self?.finish() }
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            guard let self else { return }
            if time.seconds >= maxSeconds { self.finish() }
        }
        player.play()
    }

    private func finish() {
        guard !didEnd else { return }
        didEnd = true
        player?.pause()
        onEnded?()
    }

    func teardown() {
        if let timeObserver, let player {
            player.removeTimeObserver(timeObserver)
        }
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
        }
        player?.pause()
        player = nil
        onEnded = nil
    }
}
