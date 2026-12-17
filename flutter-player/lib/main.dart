import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:media_kit/media_kit.dart';
import 'package:media_kit_video/media_kit_video.dart';

const MethodChannel _channel = MethodChannel('com.example.piliplus/player');
const String _desktopUserAgent =
    'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.2 Safari/605.1.15';
const String _bilibiliReferer = 'https://www.bilibili.com';

@pragma('vm:entry-point')
void main() {
  WidgetsFlutterBinding.ensureInitialized();
  MediaKit.ensureInitialized();
  runApp(const _PiliPlusPlayerModule());
}

/// This Flutter module intentionally renders only the media surface.
/// Detail information and playback controls belong to the native MIUIX host.
class _PiliPlusPlayerModule extends StatelessWidget {
  const _PiliPlusPlayerModule();

  @override
  Widget build(BuildContext context) {
    // Video reads MediaQuery.devicePixelRatioOf(context) internally.
    // Keep the Flutter app shell for those inherited widgets while all
    // visible playback UI remains native Compose/MIUIX.
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark(useMaterial3: false),
      home: const ColoredBox(
        color: Color(0xFF000000),
        child: _PlayerSurface(),
      ),
    );
  }
}

class _PlayerSurface extends StatefulWidget {
  const _PlayerSurface();

  @override
  State<_PlayerSurface> createState() => _PlayerSurfaceState();
}

class _PlayerSurfaceState extends State<_PlayerSurface> {
  Player? _player;
  VideoController? _videoController;
  Future<void>? _creatingPlayer;
  final List<StreamSubscription<dynamic>> _subscriptions = [];

  bool _logEnabled = false;
  bool _playerCreatedWithLog = false;
  bool _retrying = false;
  int _attemptId = 0;
  int _videoIndex = 0;
  int _audioIndex = 0;

  List<String> _videoUrls = const [];
  List<String> _audioUrls = const [];

  @override
  void initState() {
    super.initState();
    _channel.setMethodCallHandler(_handleHostCall);
    // MainActivity uses this dedicated handshake to flush queued setSource
    // commands. Keep it separate from the UI state event below.
    unawaited(_channel.invokeMethod<void>('ready'));
    unawaited(_sendState('ready'));
  }

  Future<dynamic> _handleHostCall(MethodCall call) async {
    switch (call.method) {
      case 'setSource':
        final args = Map<String, dynamic>.from(call.arguments as Map);
        await _setSource(args);
        return true;
      case 'play':
        await _player?.play();
        return true;
      case 'pause':
        await _player?.pause();
        return true;
      case 'toggle':
        final player = _player;
        if (player != null) {
          if (player.state.playing) {
            await player.pause();
          } else {
            await player.play();
          }
        }
        return true;
      case 'seek':
        final raw = call.arguments;
        final milliseconds = raw is Map
            ? (raw['positionMs'] as num?)?.toInt() ?? 0
            : (raw as num?)?.toInt() ?? 0;
        await _player?.seek(Duration(milliseconds: milliseconds));
        return true;
      case 'speed':
        final raw = call.arguments;
        final speed = raw is Map
            ? (raw['speed'] as num?)?.toDouble() ?? 1.0
            : (raw as num?)?.toDouble() ?? 1.0;
        await _player?.setRate(speed.clamp(0.25, 4.0));
        return true;
      case 'volume':
        final raw = call.arguments;
        final volume = raw is Map
            ? (raw['volume'] as num?)?.toDouble() ?? 100.0
            : (raw as num?)?.toDouble() ?? 100.0;
        await _player?.setVolume(volume.clamp(0.0, 100.0));
        return true;
      case 'stop':
        await _player?.pause();
        return true;
      case 'setLogEnabled':
        _logEnabled = (call.arguments as Map?)?['enabled'] == true;
        return true;
      default:
        throw PlatformException(
          code: 'not-implemented',
          message: 'Unknown player command: ${call.method}',
        );
    }
  }

  Future<void> _setSource(Map<String, dynamic> args) async {
    final request = ++_attemptId;
    _logEnabled = args['logEnabled'] == true;
    _videoIndex = 0;
    _audioIndex = 0;
    _videoUrls = _stringList(args['videoUrls']);
    _audioUrls = _stringList(args['audioUrls']);
    _retrying = false;

    unawaited(_sendHostLog(
      'info',
      '收到播放源：qn=${args['qualityLabel']}, codec=${args['videoCodec']}, videoUrls=${_videoUrls.length}, audioUrls=${_audioUrls.length}, cid=${args['cid']}',
    ));
    unawaited(_sendState('buffering', {'value': true}));
    unawaited(_sendState('error', {'message': ''}));

    try {
      await _ensurePlayer(logEnabled: _logEnabled);
      if (request != _attemptId) return;
      await _openCurrentSource(request);
    } catch (error, stack) {
      await _sendHostLog(
        'error',
        '播放器初始化/设置播放源失败：${_redact(error.toString())}\n$stack',
      );
      if (request == _attemptId) {
        await _sendState('buffering', {'value': false});
        await _sendState('error', {'message': _redact(error.toString())});
      }
    }
  }

  Future<void> _ensurePlayer({required bool logEnabled}) async {
    final existing = _player;
    if (existing != null && _playerCreatedWithLog == logEnabled) {
      return;
    }

    if (existing != null) {
      await _disposePlayer();
    }

    final pending = _creatingPlayer;
    if (pending != null) {
      await pending;
      return;
    }

    final creation = _createPlayer(logEnabled: logEnabled);
    _creatingPlayer = creation;
    try {
      await creation;
    } finally {
      if (identical(_creatingPlayer, creation)) {
        _creatingPlayer = null;
      }
    }
  }

  Future<void> _createPlayer({required bool logEnabled}) async {
    _playerCreatedWithLog = logEnabled;
    await _sendHostLog('info', '开始初始化 media_kit / MPV');
    final player = await Player.create(
      configuration: PlayerConfiguration(
        logLevel: logEnabled ? MPVLogLevel.info : MPVLogLevel.error,
        // Keep the same MPV defaults as original PiliPlus PLPlayer.
        options: const {
          'video-sync': 'display-resample',
          'ao': 'opensles,aaudio,audiotrack',
          'autosync': '30',
        },
      ),
    );

    try {
      final controller = await VideoController.create(
        player,
        configuration: const VideoControllerConfiguration(
          enableHardwareAcceleration: true,
          androidAttachSurfaceAfterVideoParameters: false,
          hwdec: 'mediacodec,auto-safe',
        ),
      );

      // Match PiliPlus PLPlayerController on Android. Avoid allowing mpv's
      // idle window to resize the embedded Flutter surface between sources.
      player.setProperty('force-window', 'no');
      player.setMediaHeader(
        userAgent: _desktopUserAgent,
        referer: _bilibiliReferer,
      );

      _player = player;
      _videoController = controller;
      _subscriptions.addAll([
        player.stream.playing.listen((value) {
          unawaited(_sendState('playing', {'value': value}));
          if (value) unawaited(_sendState('buffering', {'value': false}));
        }),
        player.stream.buffering.listen((value) {
          unawaited(_sendState('buffering', {'value': value}));
        }),
        player.stream.position.listen((value) {
          unawaited(_sendState('position', {'value': value.inMilliseconds}));
        }),
        player.stream.duration.listen((value) {
          unawaited(_sendState('duration', {'value': value.inMilliseconds}));
        }),
        player.stream.log.listen((entry) {
          if (_logEnabled) {
            unawaited(_sendHostLog(
              entry.level,
              '${entry.prefix}: ${_redact(entry.text)}',
            ));
          }
        }),
        player.stream.error.listen(_onPlaybackError),
      ]);

      if (mounted) setState(() {});
      await _sendHostLog('info', 'media_kit / MPV 初始化完成');
    } catch (_) {
      await player.dispose();
      rethrow;
    }
  }

  Future<void> _openCurrentSource(int request) async {
    final player = _player;
    if (player == null || request != _attemptId) return;

    if (_videoUrls.isEmpty) {
      throw StateError('没有可用的视频地址');
    }

    final video = _videoUrls[_videoIndex];
    final audio = _audioUrls.isEmpty ? null : _audioUrls[_audioIndex];
    final source = _buildOriginalPlPlayerEdl(video, audio);
    _retrying = false;

    await _sendHostLog(
      'info',
      '开始打开媒体：视频线路 ${_videoIndex + 1}/${_videoUrls.length}，'
      '音频线路 ${audio == null ? 0 : _audioIndex + 1}/${_audioUrls.length}',
    );
    await _sendState('buffering', {'value': true});

    try {
      // This EDL stream layout is copied from the original PiliPlus
      // PLPlayerController. Open first, then explicitly start playback.
      await player.open(
        Media(
          source,
          // Original PiliPlus Pref.initBuffer(): 16-second cache,
          // 4 MiB demuxer forward/back buffers and matching hysteresis.
          extras: const {
            'cache': 'yes',
            'cache-secs': '16.000',
            'demuxer-hysteresis-secs': '10.667',
            'demuxer-max-bytes': '4194304',
            'demuxer-max-back-bytes': '4194304',
          },
        ),
        play: false,
      );
      if (request != _attemptId) return;
      await player.play();
      if (request != _attemptId) return;

      await _sendHostLog('info', 'MPV 已接受播放命令');
      await _sendState('opened');
    } catch (error, stack) {
      await _sendHostLog(
        'error',
        'MPV 打开媒体失败：${_redact(error.toString())}\n$stack',
      );
      if (request == _attemptId) {
        await _tryNextSource(request, error.toString());
      }
    }
  }

  String _buildOriginalPlPlayerEdl(String video, String? audio) {
    if (audio == null || audio.isEmpty) return video;
    return 'edl://!no_chapters;%${video.length}%$video;'
        '!new_stream;!no_chapters;%${audio.length}%$audio';
  }

  void _onPlaybackError(String message) {
    unawaited(_sendHostLog('error', 'MPV：${_redact(message)}'));
    final request = _attemptId;
    if (request != 0 && !_retrying) {
      unawaited(_tryNextSource(request, message));
    }
  }

  Future<void> _tryNextSource(int request, String reason) async {
    if (_retrying || request != _attemptId) return;

    final hasMoreVideo = _videoIndex + 1 < _videoUrls.length;
    final hasMoreAudio = _audioIndex + 1 < _audioUrls.length;
    if (!hasMoreVideo && !hasMoreAudio) {
      await _sendHostLog('error', '所有视频/音频线路均失败：${_redact(reason)}');
      await _sendState('buffering', {'value': false});
      await _sendState('error', {'message': _redact(reason)});
      return;
    }

    _retrying = true;
    if (hasMoreVideo) {
      _videoIndex++;
    } else {
      _videoIndex = 0;
      _audioIndex++;
    }

    await _sendHostLog('warn', '当前线路失败，切换备用 CDN');
    await Future<void>.delayed(const Duration(milliseconds: 250));
    if (request == _attemptId) {
      await _openCurrentSource(request);
    }
  }

  List<String> _stringList(dynamic value) => value is List
      ? value.map((item) => item.toString()).where((item) => item.isNotEmpty).toList()
      : <String>[];

  String _redact(String value) {
    return value
        .replaceAll(RegExp(r'https?://[^\s?]+\?[^\s]+'), '<媒体URL及签名已隐藏>')
        .replaceAll(
          RegExp(r'(?i)(cookie|authorization|access_key|token)=([^&\s]+)'),
          r'$1=<已隐藏>',
        );
  }

  Future<void> _sendState(String name, [Map<String, dynamic>? args]) async {
    try {
      await _channel.invokeMethod<void>('event', {
        'name': name,
        'args': args ?? <String, dynamic>{},
      });
    } catch (_) {
      // The UI can be temporarily detached while the cached engine survives.
    }
  }

  Future<void> _sendHostLog(String level, String message) async {
    if (!_logEnabled) return;
    try {
      await _channel.invokeMethod<void>('log', {
        'level': level,
        'tag': 'FlutterPlayer',
        'message': _redact(message),
      });
    } catch (_) {
      // Logging must never interrupt playback.
    }
  }

  Future<void> _disposePlayer() async {
    for (final subscription in _subscriptions) {
      await subscription.cancel();
    }
    _subscriptions.clear();
    final player = _player;
    _player = null;
    _videoController = null;
    if (player != null) await player.dispose();
    if (mounted) setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final controller = _videoController;
    if (controller == null) {
      return const SizedBox.expand();
    }
    return SizedBox.expand(
      child: Video(
        controller: controller,
        controls: NoVideoControls,
        fit: BoxFit.contain,
        fill: const Color(0xFF000000),
        wakelock: true,
      ),
    );
  }

  @override
  void dispose() {
    _attemptId++;
    _channel.setMethodCallHandler(null);
    for (final subscription in _subscriptions) {
      unawaited(subscription.cancel());
    }
    _subscriptions.clear();
    final player = _player;
    _player = null;
    _videoController = null;
    if (player != null) unawaited(player.dispose());
    super.dispose();
  }
}
