import AVFoundation
import Foundation
import MediaPlayer
import MediaToolbox

/// Shared lock-protected EQ parameter snapshot read by the real-time audio tap.
final class EqParameters {
    private let lock = NSLock()
    private var _enabled: Bool = false
    private var _bandsDb: [Float] = [0, 0, 0, 0, 0]
    private var _generation: UInt64 = 1

    func update(enabled: Bool, bandsDb: [Float]) {
        lock.lock()
        _enabled = enabled
        var padded = [Float](repeating: 0, count: 5)
        for i in 0..<min(5, bandsDb.count) {
            padded[i] = max(-12.0, min(12.0, bandsDb[i]))
        }
        _bandsDb = padded
        _generation &+= 1
        lock.unlock()
    }

    func snapshot() -> (enabled: Bool, bandsDb: [Float], generation: UInt64) {
        lock.lock()
        let result = (_enabled, _bandsDb, _generation)
        lock.unlock()
        return result
    }
}

struct BiquadCoeffs {
    var b0: Double = 1
    var b1: Double = 0
    var b2: Double = 0
    var a1: Double = 0
    var a2: Double = 0
}

struct BiquadState {
    var z1: Double = 0
    var z2: Double = 0
}

/// Real-time 5-band biquad EQ state bound 1:1 to a single MTAudioProcessingTap instance.
final class TapEqContext {
    let params: EqParameters
    var sampleRate: Double = 44100.0
    var channelCount: Int = 2
    var isNonInterleaved: Bool = true
    var isFloat32: Bool = true
    var lastGeneration: UInt64 = 0
    var enabled: Bool = false
    var coeffs: [BiquadCoeffs] = Array(repeating: BiquadCoeffs(), count: 5)
    // states[band][channel]
    var states: [[BiquadState]] = Array(repeating: Array(repeating: BiquadState(), count: 8), count: 5)

    private static let centerFreqs: [Double] = [60.0, 230.0, 910.0, 4000.0, 14000.0]

    init(params: EqParameters) {
        self.params = params
    }

    func syncCoefficientsIfNeeded() {
        let snap = params.snapshot()
        guard snap.generation != lastGeneration else { return }
        lastGeneration = snap.generation
        enabled = snap.enabled
        let sr = max(8000.0, sampleRate)
        for band in 0..<5 {
            let freq = min(sr * 0.45, Self.centerFreqs[band])
            let gain = Double(snap.bandsDb[band])
            if abs(gain) < 0.05 {
                coeffs[band] = BiquadCoeffs()
            } else if band == 0 {
                coeffs[band] = Self.lowShelf(sampleRate: sr, freq: freq, gainDb: gain, q: 0.707)
            } else if band == 4 {
                coeffs[band] = Self.highShelf(sampleRate: sr, freq: freq, gainDb: gain, q: 0.707)
            } else {
                coeffs[band] = Self.peaking(sampleRate: sr, freq: freq, gainDb: gain, q: 1.2)
            }
        }
    }

    func resetStates() {
        for b in 0..<states.count {
            for c in 0..<states[b].count {
                states[b][c] = BiquadState()
            }
        }
    }

    @inline(__always)
    func processSample(_ input: Float, channel: Int) -> Float {
        guard enabled, channel < 8 else { return input }
        var x = Double(input)
        for band in 0..<5 {
            let c = coeffs[band]
            var st = states[band][channel]
            let y = c.b0 * x + st.z1
            st.z1 = c.b1 * x - c.a1 * y + st.z2
            st.z2 = c.b2 * x - c.a2 * y
            states[band][channel] = st
            x = y
        }
        // Soft limiter to prevent digital clipping on large positive boosts
        if x > 0.96 || x < -0.96 {
            x = tanh(x)
        }
        return Float(x)
    }

    private static func peaking(sampleRate: Double, freq: Double, gainDb: Double, q: Double) -> BiquadCoeffs {
        let a = pow(10.0, gainDb / 40.0)
        let w0 = 2.0 * Double.pi * freq / sampleRate
        let sinW = sin(w0)
        let cosW = cos(w0)
        let alpha = sinW / (2.0 * q)
        let a0 = 1.0 + alpha / a
        return BiquadCoeffs(
            b0: (1.0 + alpha * a) / a0,
            b1: (-2.0 * cosW) / a0,
            b2: (1.0 - alpha * a) / a0,
            a1: (-2.0 * cosW) / a0,
            a2: (1.0 - alpha / a) / a0
        )
    }

    private static func lowShelf(sampleRate: Double, freq: Double, gainDb: Double, q: Double) -> BiquadCoeffs {
        let a = pow(10.0, gainDb / 40.0)
        let w0 = 2.0 * Double.pi * freq / sampleRate
        let sinW = sin(w0)
        let cosW = cos(w0)
        let alpha = sinW / (2.0 * q)
        let twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        let a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        return BiquadCoeffs(
            b0: (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0,
            b1: (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0,
            b2: (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0,
            a1: (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0,
            a2: ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        )
    }

    private static func highShelf(sampleRate: Double, freq: Double, gainDb: Double, q: Double) -> BiquadCoeffs {
        let a = pow(10.0, gainDb / 40.0)
        let w0 = 2.0 * Double.pi * freq / sampleRate
        let sinW = sin(w0)
        let cosW = cos(w0)
        let alpha = sinW / (2.0 * q)
        let twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        let a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
        return BiquadCoeffs(
            b0: (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) / a0,
            b1: (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) / a0,
            b2: (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) / a0,
            a1: (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / a0,
            a2: ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        )
    }
}

private let eqTapInit: MTAudioProcessingTapInitCallback = { _, clientInfo, tapStorageOut in
    tapStorageOut.pointee = clientInfo
}

private let eqTapFinalize: MTAudioProcessingTapFinalizeCallback = { tap in
    let storage = MTAudioProcessingTapGetStorage(tap)
    Unmanaged<TapEqContext>.fromOpaque(storage).release()
}

private let eqTapPrepare: MTAudioProcessingTapPrepareCallback = { tap, _, processingFormat in
    let ctx = Unmanaged<TapEqContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue()
    let asbd = processingFormat.pointee
    ctx.sampleRate = asbd.mSampleRate > 0 ? asbd.mSampleRate : 44100.0
    ctx.channelCount = max(1, Int(asbd.mChannelsPerFrame))
    ctx.isFloat32 = (asbd.mFormatFlags & kAudioFormatFlagIsFloat) != 0 && asbd.mBitsPerChannel == 32
    ctx.isNonInterleaved = (asbd.mFormatFlags & kAudioFormatFlagIsNonInterleaved) != 0
    ctx.lastGeneration = 0
    ctx.resetStates()
    ctx.syncCoefficientsIfNeeded()
}

private let eqTapUnprepare: MTAudioProcessingTapUnprepareCallback = { tap in
    let ctx = Unmanaged<TapEqContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue()
    ctx.resetStates()
}

private let eqTapProcess: MTAudioProcessingTapProcessCallback = { tap, numberFrames, _, bufferListInOut, numberFramesOut, flagsOut in
    var sourceFrames: CMItemCount = 0
    let status = MTAudioProcessingTapGetSourceAudio(tap, numberFrames, bufferListInOut, flagsOut, nil, &sourceFrames)
    numberFramesOut.pointee = sourceFrames
    guard status == noErr, sourceFrames > 0 else { return }

    let ctx = Unmanaged<TapEqContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue()
    ctx.syncCoefficientsIfNeeded()
    guard ctx.enabled, ctx.isFloat32 else { return }

    let abl = UnsafeMutableAudioBufferListPointer(bufferListInOut)
    let frameCount = Int(sourceFrames)

    if ctx.isNonInterleaved || abl.count > 1 {
        for (ch, buf) in abl.enumerated() {
            guard let ptr = buf.mData?.assumingMemoryBound(to: Float.self), ch < 8 else { continue }
            let count = min(frameCount, Int(buf.mDataByteSize) / MemoryLayout<Float>.size)
            for i in 0..<count {
                ptr[i] = ctx.processSample(ptr[i], channel: ch)
            }
        }
    } else if let buf = abl.first, let ptr = buf.mData?.assumingMemoryBound(to: Float.self) {
        let channels = max(1, min(8, Int(buf.mNumberChannels)))
        let totalFloats = Int(buf.mDataByteSize) / MemoryLayout<Float>.size
        let total = min(frameCount * channels, totalFloats)
        var idx = 0
        while idx + channels <= total {
            for ch in 0..<channels {
                ptr[idx + ch] = ctx.processSample(ptr[idx + ch], channel: ch)
            }
            idx += channels
        }
    }
}

/// Native macOS CoreAudio/AVPlayer audio daemon controlled over line-delimited stdin/stdout.
/// Supports direct HTTPS AAC/MP4/HLS audio streams with custom User-Agent, seeking, volume,
/// 5-band real-time Equalizer via MTAudioProcessingTap, variable playback speed,
/// and macOS Control Center / Now Playing metadata + hardware media keys.
final class NativeAudioDaemon: NSObject {
    private var player: AVPlayer?
    private var endObserver: Any?
    private var failObserver: Any?
    private var timeObserver: Any?
    private var currentTitle: String = ""
    private var currentArtist: String = ""
    private var currentAlbum: String = ""
    private var currentVolume: Float = 0.85
    private var currentRate: Float = 1.0
    private var currentTrackGen: Int = 0
    private var isSeeking: Bool = false
    private var seekSerial: Int = 0
    private var isEndedSent = false
    private let eqParams = EqParameters()

    override init() {
        super.init()
        setupRemoteCommands()
    }

    private func emit(_ line: String) {
        if let data = (line + "\n").data(using: .utf8) {
            FileHandle.standardOutput.write(data)
        }
    }

    private func cleanupObservers() {
        if let obs = timeObserver, let p = player {
            p.removeTimeObserver(obs)
            timeObserver = nil
        }
        if let endObs = endObserver {
            NotificationCenter.default.removeObserver(endObs)
            endObserver = nil
        }
        if let failObs = failObserver {
            NotificationCenter.default.removeObserver(failObs)
            failObserver = nil
        }
    }

    func play(gen: Int, urlString: String, userAgent: String, title: String, artist: String, album: String) {
        guard let url = URL(string: urlString) else {
            emit("ERR|\(gen)|invalid_url")
            return
        }
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.cleanupObservers()
            self.currentTrackGen = gen
            self.isSeeking = false
            self.seekSerial &+= 1
            self.isEndedSent = false
            self.currentTitle = title
            self.currentArtist = artist
            self.currentAlbum = album

            let asset: AVURLAsset
            if url.isFileURL {
                asset = AVURLAsset(url: url)
            } else {
                var headers: [String: String] = [
                    "Accept": "*/*"
                ]
                if !userAgent.isEmpty {
                    headers["User-Agent"] = userAgent
                }
                asset = AVURLAsset(url: url, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
            }
            let item = AVPlayerItem(asset: asset)
            item.preferredForwardBufferDuration = 12.0
            item.audioTimePitchAlgorithm = .timeDomain
            if self.eqParams.snapshot().enabled {
                self.attachEqualizerTap(to: item, asset: asset)
            }

            if self.player == nil {
                self.player = AVPlayer(playerItem: item)
            } else {
                self.player?.replaceCurrentItem(with: item)
            }
            self.player?.automaticallyWaitsToMinimizeStalling = true
            self.player?.volume = self.currentVolume

            self.endObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: item,
                queue: .main
            ) { [weak self] _ in
                guard let self, self.currentTrackGen == gen, !self.isEndedSent else { return }
                self.isEndedSent = true
                self.emit("ENDED|\(gen)")
            }

            self.failObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemFailedToPlayToEndTime,
                object: item,
                queue: .main
            ) { [weak self] notif in
                guard let self, self.currentTrackGen == gen else { return }
                let err = (notif.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? NSError)?.localizedDescription ?? "playback_failed"
                self.emit("ERR|\(gen)|\(err)")
            }

            let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
            self.timeObserver = self.player?.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
                guard let self, self.currentTrackGen == gen, let p = self.player, let currentItem = p.currentItem else { return }
                if self.isSeeking { return }
                if currentItem.status == .failed {
                    let msg = currentItem.error?.localizedDescription ?? "stream_error"
                    self.emit("ERR|\(gen)|\(msg)")
                    return
                }
                let pos = max(0.0, CMTimeGetSeconds(time))
                let rawDur = CMTimeGetSeconds(currentItem.duration)
                let dur = (rawDur.isFinite && rawDur > 0) ? rawDur : 0.0
                let playing = (p.rate > 0.01 || p.timeControlStatus == .playing) ? 1 : 0
                let buffering = (p.timeControlStatus == .waitingToPlayAtSpecifiedRate && playing == 0) ? 1 : 0
                self.emit(String(format: "POS|%d|%.2f|%.2f|%d|%d", gen, pos, dur, playing, buffering))
                self.updateNowPlaying(elapsed: pos, duration: dur, isPlaying: playing == 1)
            }

            self.player?.play()
            if abs(self.currentRate - 1.0) > 0.01 {
                self.player?.rate = self.currentRate
            }
            self.updateNowPlaying(elapsed: 0.0, duration: 0.0, isPlaying: true)
            self.emit("STARTED|\(gen)")
        }
    }

    private func attachEqualizerTap(to item: AVPlayerItem, asset: AVURLAsset) {
        let params = self.eqParams
        Task { @MainActor [weak self, weak item] in
            guard let tracks = try? await asset.loadTracks(withMediaType: .audio),
                  let track = tracks.first else {
                return
            }
            guard let self, let item, self.player?.currentItem === item else { return }
            let ctx = TapEqContext(params: params)
            let clientInfo = Unmanaged.passRetained(ctx).toOpaque()
            var callbacks = MTAudioProcessingTapCallbacks(
                version: kMTAudioProcessingTapCallbacksVersion_0,
                clientInfo: clientInfo,
                init: eqTapInit,
                finalize: eqTapFinalize,
                prepare: eqTapPrepare,
                unprepare: eqTapUnprepare,
                process: eqTapProcess
            )
            var tapRef: MTAudioProcessingTap?
            let err = MTAudioProcessingTapCreate(kCFAllocatorDefault, &callbacks, kMTAudioProcessingTapCreationFlag_PreEffects, &tapRef)
            guard err == noErr, let tap = tapRef else {
                Unmanaged<TapEqContext>.fromOpaque(clientInfo).release()
                return
            }
            let inputParams = AVMutableAudioMixInputParameters(track: track)
            inputParams.audioTapProcessor = tap
            let mix = AVMutableAudioMix()
            mix.inputParameters = [inputParams]
            item.audioMix = mix
        }
    }

    func pause() {
        DispatchQueue.main.async { [weak self] in
            self?.player?.pause()
        }
    }

    func resume() {
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.player?.play()
            if abs(self.currentRate - 1.0) > 0.01 {
                self.player?.rate = self.currentRate
            }
        }
    }

    func stop() {
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.currentTrackGen &+= 1
            self.isSeeking = false
            self.player?.pause()
            self.player?.replaceCurrentItem(with: nil)
            self.cleanupObservers()
        }
    }

    func seek(seconds: Double) {
        DispatchQueue.main.async { [weak self] in
            guard let self, let p = self.player, let currentItem = p.currentItem else { return }
            self.seekSerial &+= 1
            let mySeek = self.seekSerial
            let gen = self.currentTrackGen
            self.isSeeking = true
            let clamped = max(0.0, seconds)
            let target = CMTime(seconds: clamped, preferredTimescale: 600)
            p.seek(to: target, toleranceBefore: CMTime(seconds: 0.1, preferredTimescale: 600), toleranceAfter: CMTime(seconds: 0.1, preferredTimescale: 600)) { [weak self] _ in
                guard let self, self.seekSerial == mySeek, self.currentTrackGen == gen else { return }
                self.isSeeking = false
                let pos = max(0.0, CMTimeGetSeconds(p.currentTime()))
                let rawDur = CMTimeGetSeconds(currentItem.duration)
                let dur = (rawDur.isFinite && rawDur > 0) ? rawDur : 0.0
                let playing = (p.rate > 0.01 || p.timeControlStatus == .playing) ? 1 : 0
                let buffering = (p.timeControlStatus == .waitingToPlayAtSpecifiedRate && playing == 0) ? 1 : 0
                self.emit(String(format: "POS|%d|%.2f|%.2f|%d|%d", gen, pos, dur, playing, buffering))
                self.updateNowPlaying(elapsed: pos, duration: dur, isPlaying: playing == 1)
            }
        }
    }

    func setVolume(_ vol: Float) {
        DispatchQueue.main.async { [weak self] in
            let clamped = max(0.0, min(1.0, vol))
            self?.currentVolume = clamped
            self?.player?.volume = clamped
        }
    }

    func setRate(_ rate: Float) {
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            let clamped = max(0.5, min(2.0, rate))
            self.currentRate = clamped
            if let p = self.player, (p.rate > 0.01 || p.timeControlStatus == .playing || p.timeControlStatus == .waitingToPlayAtSpecifiedRate) {
                p.rate = clamped
            }
        }
    }

    func setEqualizer(enabled: Bool, bandsDb: [Float]) {
        eqParams.update(enabled: enabled, bandsDb: bandsDb)
        if enabled {
            DispatchQueue.main.async { [weak self] in
                guard let self, let item = self.player?.currentItem, item.audioMix == nil,
                      let asset = item.asset as? AVURLAsset else { return }
                self.attachEqualizerTap(to: item, asset: asset)
            }
        }
    }

    private func setupRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.pauseCommand.isEnabled = true
        center.togglePlayPauseCommand.isEnabled = true
        center.nextTrackCommand.isEnabled = true
        center.previousTrackCommand.isEnabled = true

        center.playCommand.addTarget { [weak self] _ in
            self?.emit("CMD|PLAY")
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            self?.emit("CMD|PAUSE")
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            self?.emit("CMD|TOGGLE")
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            self?.emit("CMD|NEXT")
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            self?.emit("CMD|PREV")
            return .success
        }
    }

    private func updateNowPlaying(elapsed: Double, duration: Double, isPlaying: Bool) {
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: currentTitle,
            MPMediaItemPropertyArtist: currentArtist,
            MPMediaItemPropertyAlbumTitle: currentAlbum,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: elapsed,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? Double(currentRate) : 0.0
        ]
        if duration > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = duration
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}

let daemon = NativeAudioDaemon()

DispatchQueue.global(qos: .userInitiated).async {
    while let line = readLine(strippingNewline: true) {
        if line == "QUIT" {
            exit(0)
        } else if line == "PAUSE" {
            daemon.pause()
        } else if line == "RESUME" {
            daemon.resume()
        } else if line == "STOP" {
            daemon.stop()
        } else if line.hasPrefix("SEEK|") {
            let val = Double(line.dropFirst(5)) ?? 0.0
            daemon.seek(seconds: val)
        } else if line.hasPrefix("VOL|") {
            let val = Float(line.dropFirst(4)) ?? 0.85
            daemon.setVolume(val)
        } else if line.hasPrefix("RATE|") {
            let val = Float(line.dropFirst(5)) ?? 1.0
            daemon.setRate(val)
        } else if line.hasPrefix("EQ|") {
            let parts = line.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
            if parts.count >= 7 {
                let enabled = (parts[1] == "1" || parts[1].lowercased() == "true")
                let bands = (2..<7).map { Float(parts[$0]) ?? 0.0 }
                daemon.setEqualizer(enabled: enabled, bandsDb: bands)
            }
        } else if line.hasPrefix("PLAY|") {
            let parts = line.split(separator: "|", maxSplits: 6, omittingEmptySubsequences: false).map(String.init)
            if parts.count >= 7, let gen = Int(parts[1]) {
                daemon.play(
                    gen: gen,
                    urlString: parts[2],
                    userAgent: parts[3],
                    title: parts[4],
                    artist: parts[5],
                    album: parts[6]
                )
            } else if parts.count >= 6 {
                daemon.play(
                    gen: 0,
                    urlString: parts[1],
                    userAgent: parts[2],
                    title: parts[3],
                    artist: parts[4],
                    album: parts[5]
                )
            }
        }
    }
    exit(0)
}

RunLoop.main.run()
